package wallhex.crawler.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import wallhex.crawler.event.CrawlEvent;
import wallhex.crawler.graph.ClientGraph;
import wallhex.crawler.graph.ReplayPath;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.CrawlCounters;
import wallhex.crawler.model.CrawlResult;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ElementTarget;
import wallhex.crawler.model.PageForm;
import wallhex.crawler.model.PageRequest;
import wallhex.crawler.model.TaskForm;
import wallhex.crawler.model.TaskRequest;
import wallhex.crawler.model.TaskStatus;
import wallhex.crawler.policy.CrawlingPolicy;
import wallhex.crawler.queue.TaskQueue;
import wallhex.crawler.util.UrlNormalizer;
import wallhex.crawler.worker.TaskExecutor;

public class CrawlerEngine {

  private static final Logger log = LoggerFactory.getLogger(CrawlerEngine.class);

  private final TaskExecutor executor;
  private final CrawlingPolicy policy;
  private final String rootUrl;

  private ClientGraph graph;
  private TaskQueue queue;
  private List<TaskRequest> requests;
  private List<PageRequest> pageRequests;
  private Set<String> pagesWithLoadRequests;
  private List<TaskForm> forms;
  private List<PageForm> pageForms;
  private Set<String> pagesWithForms;
  private CrawlTask currentTask;
  private int executedTasks;
  private int failedTasks;
  private int reloadsAvoided;
  private int skippedByPolicy;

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
      graph = new ClientGraph(rootUrl);
      queue = new TaskQueue();
      requests = new ArrayList<>();
      pageRequests = new ArrayList<>();
      pagesWithLoadRequests = new HashSet<>();
      forms = new ArrayList<>();
      pageForms = new ArrayList<>();
      pagesWithForms = new HashSet<>();
      currentTask = null;
      executedTasks = 0;
      failedTasks = 0;
      reloadsAvoided = 0;
      skippedByPolicy = 0;

      log.info("Opening root {}", rootUrl);
      BrowserObservation rootObservation = executor.open(rootUrl, this::handle);

      handle(
          new CrawlEvent.PageObserved(
              rootObservation.url(), rootObservation.interactionCandidates()));

      while (!policy.shouldStop(graph.pageCount(), queue.executedCount())) {
        Optional<CrawlTask> next = queue.dequeue();
        if (next.isEmpty()) {
          log.info("Queue is empty, stopping");
          break;
        }
        process(next.get());
      }
      if (policy.shouldStop(graph.pageCount(), queue.executedCount())) {
        log.info(
            "Policy limit reached (pages={}, actions={}), stopping",
            graph.pageCount(),
            queue.executedCount());
      }

      return new CrawlResult(
          graph,
          requests,
          pageRequests,
          forms,
          pageForms,
          new CrawlCounters(
              executedTasks, failedTasks, reloadsAvoided, queue.pendingCount(), skippedByPolicy));
    }
  }

  private void process(CrawlTask task) {
    log.info(
        "Task #{} depth={} click '{}' ({}) on {}",
        executedTasks + 1,
        task.depth(),
        task.action().expectedText(),
        task.action().selector(),
        task.pageUrl());
    currentTask = task;
    ReplayPath path = graph.replayPathTo(task.pageUrl(), task.action());
    executor.execute(task, path, this::handle);

    if (queue.statusOf(task).equals(Optional.of(TaskStatus.RUNNING))) {
      log.warn("  Executor reported no outcome, counting the task as failed");
      queue.fail(task);
      executedTasks++;
      failedTasks++;
    }
  }

  private void handle(CrawlEvent event) {
    switch (event) {
      case CrawlEvent.PageObserved e -> {
        if (!policy.isInScope(e.url())) {
          log.info("  PAGE {} is out of scope, not registered", e.url());
          return;
        }
        log.info("  PAGE {} ({} candidates)", e.url(), e.candidates().size());
        e.candidates().forEach(candidate -> graph.addComponent(e.url(), candidate));
        int depth = currentTask == null ? 1 : currentTask.depth() + 1;
        schedule(e.url(), e.candidates(), depth);
      }
      case CrawlEvent.ComponentsRevealed e -> {
        log.info("  REVEALED {} component(s) on {}", e.revealed().size(), e.pageUrl());
        e.revealed()
            .forEach(component -> graph.addCausalEdge(e.pageUrl(), e.task().action(), component));
        schedule(e.pageUrl(), e.revealed(), e.task().depth() + 1);
      }
      case CrawlEvent.NavigationOccurred e -> {
        if (!policy.isInScope(e.toUrl())) {
          log.info("  NAVIGATED {} -> {} is out of scope, not registered", e.fromUrl(), e.toUrl());
          return;
        }
        log.info("  NAVIGATED {} -> {}", e.fromUrl(), e.toUrl());
        graph.addNavigationEdge(e.task().pageUrl(), e.task().action(), e.toUrl());
      }
      case CrawlEvent.RequestsCaptured e -> {
        var inScope = e.requests().stream().filter(r -> policy.isInScope(r.url())).toList();
        log.info(
            "  {} request(s) captured, {} out of scope dropped",
            inScope.size(),
            e.requests().size() - inScope.size());
        inScope.forEach(request -> requests.add(new TaskRequest(e.task(), request)));
      }
      case CrawlEvent.PageRequestsCaptured e -> {
        if (pagesWithLoadRequests.add(UrlNormalizer.normalizeUrl(e.pageUrl()))) {
          var inScope = e.requests().stream().filter(r -> policy.isInScope(r.url())).toList();
          log.info(
              "  {} request(s) captured on first load of {}, {} out of scope dropped",
              inScope.size(),
              e.pageUrl(),
              e.requests().size() - inScope.size());
          inScope.forEach(request -> pageRequests.add(new PageRequest(e.pageUrl(), request)));
        }
      }
      case CrawlEvent.FormsDiscovered e -> {
        var inScope = e.forms().stream().filter(f -> policy.isInScope(f.action())).toList();
        log.info(
            "  {} form(s) revealed, {} out of scope dropped",
            inScope.size(),
            e.forms().size() - inScope.size());
        inScope.forEach(form -> forms.add(new TaskForm(e.task(), form)));
      }
      case CrawlEvent.PageFormsDiscovered e -> {
        if (pagesWithForms.add(UrlNormalizer.normalizeUrl(e.pageUrl()))) {
          var inScope = e.forms().stream().filter(f -> policy.isInScope(f.action())).toList();
          log.info(
              "  {} form(s) found on first load of {}, {} out of scope dropped",
              inScope.size(),
              e.pageUrl(),
              e.forms().size() - inScope.size());
          inScope.forEach(form -> pageForms.add(new PageForm(e.pageUrl(), form)));
        }
      }
      case CrawlEvent.TaskFinished e -> {
        queue.complete(e.task());
        executedTasks++;
        if (e.reachedWithoutReload()) {
          reloadsAvoided++;
        }
        log.info("  OK reloadWasAvoided={}", e.reachedWithoutReload());
      }
      case CrawlEvent.TaskFailed e -> {
        queue.fail(e.task());
        executedTasks++;
        failedTasks++;
        log.warn("  FAILED [{}] {}", e.error().kind(), e.error().message());
      }
    }
  }

  private void schedule(String pageUrl, List<ElementTarget> candidates, int depth) {
    if (!policy.isInScope(pageUrl)) {
      return;
    }
    for (ElementTarget candidate : candidates) {
      CrawlTask task = new CrawlTask(pageUrl, candidate, depth);
      if (policy.canSchedule(task)) {
        queue.enqueue(task);
      } else {
        skippedByPolicy++;
      }
    }
  }
}
