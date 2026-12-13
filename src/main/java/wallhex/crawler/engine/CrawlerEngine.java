package wallhex.crawler.engine;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import wallhex.crawler.browser.BrowserObservation;
import wallhex.crawler.browser.ElementTarget;
import wallhex.crawler.capture.PageRequest;
import wallhex.crawler.capture.TaskRequest;
import wallhex.crawler.event.CrawlEvent;
import wallhex.crawler.form.FormTarget;
import wallhex.crawler.form.PageForm;
import wallhex.crawler.graph.ClientGraph;
import wallhex.crawler.graph.ReplayPath;
import wallhex.crawler.result.CrawlCounters;
import wallhex.crawler.result.CrawlResult;
import wallhex.crawler.result.ErrorKind;
import wallhex.crawler.result.ExecutionError;
import wallhex.crawler.scheduling.CrawlingPolicy;
import wallhex.crawler.scheduling.SkipReason;
import wallhex.crawler.scheduling.TaskQueue;
import wallhex.crawler.task.ClickTask;
import wallhex.crawler.task.CrawlTask;
import wallhex.crawler.task.SubmitTask;
import wallhex.crawler.task.TaskForm;
import wallhex.crawler.task.TaskStatus;
import wallhex.crawler.util.UrlNormalizer;
import wallhex.crawler.worker.TaskExecutor;

public class CrawlerEngine {

  private static final Logger log = LoggerFactory.getLogger(CrawlerEngine.class);

  private final TaskExecutor executor;
  private final CrawlingPolicy policy;
  private final String rootUrl;
  private final Clock clock;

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
  private Map<SkipReason, Integer> skippedByReason;
  private Map<ErrorKind, Integer> failuresByKind;
  private List<ExecutionError> failures;

  public CrawlerEngine(TaskExecutor executor, CrawlingPolicy policy, String rootUrl) {
    this(executor, policy, rootUrl, Clock.systemUTC());
  }

  public CrawlerEngine(TaskExecutor executor, CrawlingPolicy policy, String rootUrl, Clock clock) {
    if (executor == null) {
      throw new IllegalArgumentException("executor must not be null");
    }
    if (policy == null) {
      throw new IllegalArgumentException("policy must not be null");
    }
    if (rootUrl == null || rootUrl.isBlank()) {
      throw new IllegalArgumentException("rootUrl must not be blank");
    }
    if (clock == null) {
      throw new IllegalArgumentException("clock must not be null");
    }
    this.executor = executor;
    this.policy = policy;
    this.rootUrl = rootUrl;
    this.clock = clock;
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
      skippedByReason = new EnumMap<>(SkipReason.class);
      failuresByKind = new EnumMap<>(ErrorKind.class);
      failures = new ArrayList<>();

      Instant start = clock.instant();

      log.info("Opening root {}", rootUrl);
      BrowserObservation rootObservation = executor.open(rootUrl, this::handle);

      handle(
          new CrawlEvent.PageObserved(
              rootObservation.url(), rootObservation.interactionCandidates()));

      while (!policy.shouldStop(graph.pageCount(), elapsedSince(start))) {
        Optional<CrawlTask> next = queue.dequeue();
        if (next.isEmpty()) {
          log.info("Queue is empty, stopping");
          break;
        }
        process(next.get());
      }
      Duration elapsed = elapsedSince(start);
      if (policy.shouldStop(graph.pageCount(), elapsed)) {
        log.info(
            "Policy limit reached (pages={}, elapsed={}s), stopping",
            graph.pageCount(),
            elapsed.toSeconds());
      }

      return new CrawlResult(
          graph,
          requests,
          pageRequests,
          forms,
          pageForms,
          new CrawlCounters(
              executedTasks,
              failedTasks,
              reloadsAvoided,
              queue.pendingCount(),
              skippedByPolicy,
              skippedByReason,
              failuresByKind),
          failures,
          elapsed);
    }
  }

  private Duration elapsedSince(Instant start) {
    return Duration.between(start, clock.instant());
  }

  private void process(CrawlTask task) {
    ReplayPath path =
        switch (task) {
          case ClickTask click -> {
            log.info(
                "Task #{} depth={} click '{}' ({}) on {}",
                executedTasks + 1,
                click.depth(),
                click.action().expectedText(),
                click.action().selector(),
                click.pageUrl());
            yield graph.replayPathTo(click.pageUrl(), click.action());
          }
          case SubmitTask submit -> {
            log.info(
                "Task #{} depth={} submit {} {} on {}",
                executedTasks + 1,
                submit.depth(),
                submit.form().method(),
                submit.form().action(),
                submit.pageUrl());
            yield pathToForm(submit);
          }
        };
    currentTask = task;
    executor.execute(task, path, this::handle);

    if (queue.statusOf(task).equals(Optional.of(TaskStatus.RUNNING))) {
      log.warn("  Executor reported no outcome, counting the task as failed");
      queue.fail(task);
      executedTasks++;
      recordFailure(new ExecutionError(task, ErrorKind.NO_OUTCOME, "executor reported no outcome"));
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
        switch (e.task()) {
          case ClickTask click ->
              e.revealed()
                  .forEach(
                      component -> graph.addCausalEdge(e.pageUrl(), click.action(), component));
          case SubmitTask ignored -> {}
        }
        schedule(e.pageUrl(), e.revealed(), e.task().depth() + 1);
      }
      case CrawlEvent.NavigationOccurred e -> {
        if (!policy.isInScope(e.toUrl())) {
          log.info("  NAVIGATED {} -> {} is out of scope, not registered", e.fromUrl(), e.toUrl());
          return;
        }
        log.info("  NAVIGATED {} -> {}", e.fromUrl(), e.toUrl());
        switch (e.task()) {
          case ClickTask click ->
              graph.addNavigationEdge(click.pageUrl(), click.action(), e.toUrl());
          case SubmitTask ignored -> graph.addPage(e.toUrl());
        }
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
        switch (e.task()) {
          case ClickTask click -> scheduleForms(click.pageUrl(), click, inScope, click.depth() + 1);
          case SubmitTask ignored -> {}
        }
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
          int depth = currentTask == null ? 1 : currentTask.depth() + 1;
          scheduleForms(e.pageUrl(), null, inScope, depth);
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
        recordFailure(e.error());
        log.warn("  FAILED [{}] {}", e.error().kind(), e.error().message());
      }
    }
  }

  private void recordFailure(ExecutionError error) {
    failedTasks++;
    failuresByKind.merge(error.kind(), 1, Integer::sum);
    failures.add(error);
  }

  private ReplayPath pathToForm(SubmitTask submit) {
    if (submit.revealedBy() == null) {
      return graph.replayPathToPage(submit.pageUrl());
    }
    ElementTarget revealingClick = submit.revealedBy().action();
    ReplayPath toClick = graph.replayPathTo(submit.pageUrl(), revealingClick);
    List<ElementTarget> actions = new ArrayList<>(toClick.actions());
    actions.add(revealingClick);
    return new ReplayPath(toClick.startUrl(), actions);
  }

  private void scheduleForms(
      String pageUrl, ClickTask revealedBy, List<FormTarget> candidates, int depth) {
    if (!policy.isInScope(pageUrl)) {
      return;
    }
    for (FormTarget form : candidates) {
      if (form.selector() == null) {
        log.info("  FORM {} has no selector, cannot be found again, not scheduled", form.action());
        continue;
      }
      SubmitTask task = new SubmitTask(pageUrl, form, revealedBy, depth);
      Optional<SkipReason> skipReason = policy.skipReason(task);
      if (skipReason.isEmpty()) {
        graph.addPage(pageUrl);
        queue.enqueue(task);
      } else {
        countSkipped(skipReason.get());
      }
    }
  }

  private void schedule(String pageUrl, List<ElementTarget> candidates, int depth) {
    if (!policy.isInScope(pageUrl)) {
      return;
    }
    for (ElementTarget candidate : candidates) {
      CrawlTask task = new ClickTask(pageUrl, candidate, depth);
      Optional<SkipReason> skipReason = policy.skipReason(task);
      if (skipReason.isEmpty()) {
        queue.enqueue(task);
      } else {
        countSkipped(skipReason.get());
      }
    }
  }

  private void countSkipped(SkipReason reason) {
    skippedByPolicy++;
    skippedByReason.merge(reason, 1, Integer::sum);
  }
}
