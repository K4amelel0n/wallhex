package wallhex.crawler.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import wallhex.crawler.graph.ReplayPlan;
import wallhex.crawler.graph.StateFingerprint;
import wallhex.crawler.graph.StateGraph;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.CrawlCounters;
import wallhex.crawler.model.CrawlResult;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ErrorKind;
import wallhex.crawler.model.ExecutionResult;
import wallhex.crawler.model.TaskRequest;
import wallhex.crawler.policy.CrawlingPolicy;
import wallhex.crawler.queue.TaskQueue;
import wallhex.crawler.worker.TaskExecutor;

public class CrawlerEngine {

  private final TaskExecutor executor;
  private final CrawlingPolicy policy;
  private final String rootUrl;

  private StateGraph graph;
  private TaskQueue queue;
  private List<TaskRequest> requests;
  private int executedTasks;
  private int failedTasks;
  private int reloadsAvoided;

  public CrawlerEngine(TaskExecutor executor, CrawlingPolicy policy, String rootUrl) {
    if (executor == null) {
      throw new IllegalArgumentException("executor must not be null");
    }
    if (policy == null) {
      throw new IllegalArgumentException("policy must not be null");
    }
    if (rootUrl == null || rootUrl.isBlank()) {
      throw new IllegalArgumentException("rootUrl must not be blank");
    }
    this.executor = executor;
    this.policy = policy;
    this.rootUrl = rootUrl;
  }

  public CrawlResult crawl() {
    try (executor) {
      BrowserObservation rootObservation = executor.open(rootUrl);
      StateFingerprint root = new StateFingerprint(rootObservation);

      graph = new StateGraph(root);
      queue = new TaskQueue();
      requests = new ArrayList<>();
      executedTasks = 0;
      failedTasks = 0;
      reloadsAvoided = 0;

      schedule(root, rootObservation, 1);

      while (!policy.shouldStop(graph.stateCount(), queue.executedCount())) {
        Optional<CrawlTask> next = queue.dequeue();
        if (next.isEmpty()) {
          break;
        }
        process(next.get());
      }

      return new CrawlResult(
          graph, requests, new CrawlCounters(executedTasks, failedTasks, reloadsAvoided));
    }
  }

  private void process(CrawlTask task) {
    ExecutionResult result = executeWithRetry(task);
    executedTasks++;

    switch (result) {
      case ExecutionResult.Failure failure -> {
        queue.fail(task);
        failedTasks++;
      }
      case ExecutionResult.Success success -> onSuccess(task, success);
    }
  }

  private ExecutionResult executeWithRetry(CrawlTask task) {
    ReplayPlan plan = graph.replayPlan(task.sourceState());
    ExecutionResult result = executor.execute(task, plan);

    if (!isEntryNotAddressable(result)) {
      return result;
    }

    graph.markNotUrlAddressable(plan.startState());
    ReplayPlan rootPlan = graph.rootReplayPlan(task.sourceState());
    if (rootPlan.equals(plan)) {
      return result;
    }
    return executor.execute(task, rootPlan);
  }

  private static boolean isEntryNotAddressable(ExecutionResult result) {
    return result instanceof ExecutionResult.Failure failure
        && failure.error().kind() == ErrorKind.ENTRY_NOT_ADDRESSABLE;
  }

  private void onSuccess(CrawlTask task, ExecutionResult.Success success) {
    queue.complete(task);
    if (success.reachedWithoutReload()) {
      reloadsAvoided++;
    }
    success
        .actionResult()
        .requests()
        .forEach(request -> requests.add(new TaskRequest(task, request)));

    BrowserObservation observation = success.observation();
    StateFingerprint target = new StateFingerprint(observation);
    boolean isNew = graph.registerTransition(task.sourceState(), task.action(), target);
    if (isNew) {
      schedule(target, observation, task.depth() + 1);
    }
  }

  private void schedule(StateFingerprint state, BrowserObservation observation, int depth) {
    if (!policy.isInScope(observation.url())) {
      return;
    }
    observation.interactionCandidates().stream()
        .map(candidate -> new CrawlTask(state, candidate, depth))
        .filter(policy::canSchedule)
        .forEach(queue::enqueue);
  }
}
