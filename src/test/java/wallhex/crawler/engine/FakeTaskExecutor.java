package wallhex.crawler.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import wallhex.crawler.graph.ReplayPlan;
import wallhex.crawler.graph.StateFingerprint;
import wallhex.crawler.model.ActionResult;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.CapturedRequest;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ElementTarget;
import wallhex.crawler.model.ErrorKind;
import wallhex.crawler.model.ExecutionError;
import wallhex.crawler.model.ExecutionResult;
import wallhex.crawler.worker.TaskExecutor;

class FakeTaskExecutor implements TaskExecutor {

  record Execution(CrawlTask task, ReplayPlan plan) {}

  private record Page(String url, List<String> buttons) {}

  private static final String BASE = "https://example.com";

  private final Map<String, Page> pages = new LinkedHashMap<>();
  private final Map<String, String> links = new HashMap<>();
  private final Map<String, List<CapturedRequest>> requests = new HashMap<>();
  private final Map<String, ErrorKind> failures = new HashMap<>();
  private final Set<String> rejectedEntries = new HashSet<>();
  private RuntimeException openFailure;
  private StateFingerprint lastState;

  final List<Execution> executions = new ArrayList<>();
  boolean closed;

  FakeTaskExecutor page(String id, String location, String... buttons) {
    String url = location.startsWith("http") ? location : BASE + location;
    pages.put(id, new Page(url, List.of(buttons)));
    return this;
  }

  FakeTaskExecutor link(String from, String button, String to) {
    links.put(from + ":" + button, to);
    return this;
  }

  FakeTaskExecutor request(String from, String button, String path) {
    requests
        .computeIfAbsent(from + ":" + button, key -> new ArrayList<>())
        .add(new CapturedRequest(BASE + path, "GET", null, "fetch"));
    return this;
  }

  FakeTaskExecutor fail(String from, String button, ErrorKind kind) {
    failures.put(from + ":" + button, kind);
    return this;
  }

  FakeTaskExecutor rejectEntry(String page) {
    rejectedEntries.add(page);
    return this;
  }

  FakeTaskExecutor failOpen(RuntimeException failure) {
    openFailure = failure;
    return this;
  }

  String rootUrl() {
    return pages.values().iterator().next().url();
  }

  StateFingerprint state(String id) {
    return new StateFingerprint(observation(id));
  }

  List<Execution> executionsOf(String page, String button) {
    return executions.stream()
        .filter(execution -> execution.task().sourceState().equals(state(page)))
        .filter(execution -> execution.task().action().identityKey().equals(button))
        .toList();
  }

  @Override
  public BrowserObservation open(String url) {
    if (openFailure != null) {
      throw openFailure;
    }
    String id =
        pages.entrySet().stream()
            .filter(entry -> entry.getValue().url().equals(url))
            .map(Map.Entry::getKey)
            .findFirst()
            .orElseThrow();
    lastState = state(id);
    return observation(id);
  }

  @Override
  public ExecutionResult execute(CrawlTask task, ReplayPlan plan) {
    executions.add(new Execution(task, plan));

    String source = idOf(task.sourceState());
    String button = task.action().identityKey();
    String key = source + ":" + button;

    if (rejectedEntries.stream().anyMatch(id -> state(id).equals(plan.startState()))) {
      return failure(task, ErrorKind.ENTRY_NOT_ADDRESSABLE);
    }
    if (failures.containsKey(key)) {
      return failure(task, failures.get(key));
    }

    String target = links.getOrDefault(key, source);
    boolean withoutReload = task.sourceState().equals(lastState);
    lastState = state(target);
    return new ExecutionResult.Success(
        observation(target),
        new ActionResult(requests.getOrDefault(key, List.of())),
        withoutReload);
  }

  @Override
  public void close() {
    closed = true;
  }

  private ExecutionResult failure(CrawlTask task, ErrorKind kind) {
    return new ExecutionResult.Failure(new ExecutionError(task, kind, "fake " + kind));
  }

  private String idOf(StateFingerprint state) {
    return pages.keySet().stream()
        .filter(id -> state(id).equals(state))
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("Unknown state: " + state));
  }

  private BrowserObservation observation(String id) {
    Page page = pages.get(id);
    List<ElementTarget> candidates =
        page.buttons().stream()
            .map(button -> new ElementTarget("#" + button, button, button))
            .toList();
    return new BrowserObservation(page.url(), "", candidates);
  }
}
