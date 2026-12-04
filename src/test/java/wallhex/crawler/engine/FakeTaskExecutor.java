package wallhex.crawler.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import wallhex.crawler.event.CrawlEvent;
import wallhex.crawler.event.CrawlListener;
import wallhex.crawler.graph.ReplayPath;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.CapturedRequest;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ElementTarget;
import wallhex.crawler.model.ErrorKind;
import wallhex.crawler.model.ExecutionError;
import wallhex.crawler.worker.TaskExecutor;

class FakeTaskExecutor implements TaskExecutor {

  record Execution(CrawlTask task, ReplayPath path) {}

  private record Page(String url, List<String> buttons) {}

  private static final String BASE = "https://example.com";

  private final Map<String, Page> pages = new LinkedHashMap<>();
  private final Map<String, String> hrefs = new HashMap<>();
  private final Map<String, String> links = new HashMap<>();
  private final Map<String, List<String>> reveals = new HashMap<>();
  private final Map<String, List<CapturedRequest>> requests = new HashMap<>();
  private final Map<String, List<CapturedRequest>> loadRequests = new HashMap<>();
  private final Map<String, ErrorKind> failures = new HashMap<>();
  private RuntimeException openFailure;
  private boolean silent;
  private String lastUrl;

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

  FakeTaskExecutor href(String from, String button, String href) {
    hrefs.put(from + ":" + button, href);
    return this;
  }

  FakeTaskExecutor reveal(String from, String button, String... revealed) {
    reveals.put(from + ":" + button, List.of(revealed));
    return this;
  }

  FakeTaskExecutor request(String from, String button, String path) {
    requests
        .computeIfAbsent(from + ":" + button, key -> new ArrayList<>())
        .add(new CapturedRequest(absolute(path), "GET", null, "fetch"));
    return this;
  }

  FakeTaskExecutor loadRequest(String page, String path) {
    loadRequests
        .computeIfAbsent(page, key -> new ArrayList<>())
        .add(new CapturedRequest(absolute(path), "GET", null, "fetch"));
    return this;
  }

  private static String absolute(String path) {
    return path.startsWith("http") ? path : BASE + path;
  }

  FakeTaskExecutor fail(String from, String button, ErrorKind kind) {
    failures.put(from + ":" + button, kind);
    return this;
  }

  FakeTaskExecutor failOpen(RuntimeException failure) {
    openFailure = failure;
    return this;
  }

  FakeTaskExecutor silent() {
    silent = true;
    return this;
  }

  String rootUrl() {
    return pages.values().iterator().next().url();
  }

  String url(String id) {
    return pages.get(id).url();
  }

  List<Execution> executionsOf(String page, String button) {
    return executions.stream()
        .filter(execution -> execution.task().pageUrl().equals(url(page)))
        .filter(execution -> execution.task().action().identityKey().equals(button))
        .toList();
  }

  @Override
  public BrowserObservation open(String url, CrawlListener listener) {
    if (openFailure != null) {
      throw openFailure;
    }
    lastUrl = url;
    String id = idOf(url);
    listener.onEvent(
        new CrawlEvent.PageRequestsCaptured(url, loadRequests.getOrDefault(id, List.of())));
    return observation(id);
  }

  @Override
  public void execute(CrawlTask task, ReplayPath path, CrawlListener listener) {
    executions.add(new Execution(task, path));
    if (silent) {
      return;
    }

    String source = idOf(task.pageUrl());
    String button = task.action().identityKey();
    String key = source + ":" + button;

    if (failures.containsKey(key)) {
      lastUrl = null;
      listener.onEvent(
          new CrawlEvent.TaskFailed(
              task, new ExecutionError(task, failures.get(key), "fake " + failures.get(key))));
      return;
    }

    boolean withoutReload = path.startUrl().equals(lastUrl) && path.actions().isEmpty();
    if (!withoutReload) {
      listener.onEvent(
          new CrawlEvent.PageRequestsCaptured(
              path.startUrl(), loadRequests.getOrDefault(source, List.of())));
    }
    listener.onEvent(new CrawlEvent.RequestsCaptured(task, requests.getOrDefault(key, List.of())));

    String target = links.get(key);
    if (target != null && !url(target).equals(task.pageUrl())) {
      listener.onEvent(new CrawlEvent.NavigationOccurred(task, task.pageUrl(), url(target)));
      BrowserObservation observation = observation(target);
      listener.onEvent(
          new CrawlEvent.PageObserved(observation.url(), observation.interactionCandidates()));
      lastUrl = url(target);
    } else {
      List<String> revealed = reveals.getOrDefault(key, List.of());
      if (!revealed.isEmpty()) {
        listener.onEvent(
            new CrawlEvent.ComponentsRevealed(
                task, task.pageUrl(), revealed.stream().map(FakeTaskExecutor::target).toList()));
      }
      lastUrl = task.pageUrl();
    }
    listener.onEvent(new CrawlEvent.TaskFinished(task, withoutReload));
  }

  @Override
  public void close() {
    closed = true;
  }

  private String idOf(String url) {
    return pages.entrySet().stream()
        .filter(entry -> entry.getValue().url().equals(url))
        .map(Map.Entry::getKey)
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("Unknown url: " + url));
  }

  private BrowserObservation observation(String id) {
    Page page = pages.get(id);
    List<ElementTarget> candidates =
        page.buttons().stream()
            .map(
                button -> {
                  ElementTarget plain = target(button);
                  return new ElementTarget(
                      plain.selector(),
                      plain.identityKey(),
                      plain.expectedText(),
                      hrefs.get(id + ":" + button));
                })
            .toList();
    return new BrowserObservation(page.url(), "", candidates);
  }

  static ElementTarget target(String button) {
    return new ElementTarget("#" + button, button, button);
  }
}
