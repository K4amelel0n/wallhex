package wallhex.crawler.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.browser.BrowserObservation;
import wallhex.crawler.browser.ElementTarget;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.config.BrowserConfig;
import wallhex.crawler.event.CrawlEvent;
import wallhex.crawler.form.FormTarget;
import wallhex.crawler.graph.ReplayPath;
import wallhex.crawler.result.ErrorKind;
import wallhex.crawler.task.ClickTask;
import wallhex.crawler.task.CrawlTask;
import wallhex.crawler.task.SubmitTask;

class CrawlerWorkerTest {

  private static final String HOME_PAGE =
      """
      <button id="leave" onclick="location.href='/covered'">Leave</button>
      <button id="next" onclick="location.href='/remove'">Next</button>
      <button id="quiet">Quiet</button>
      <button id="go" onclick="fetch('/api/go', {method: 'POST', body: 'x=1'})">Go</button>
      <button id="a" onclick="
        fetch('/api/a');
        addButton('b', 'Beta', function () {
          fetch('/api/b');
          addButton('c', 'Gamma', function () { fetch('/api/c'); });
        });">Alpha</button>
      <script>
        function addButton(id, label, handler) {
          var button = document.createElement('button');
          button.id = id;
          button.textContent = label;
          button.onclick = handler;
          document.body.appendChild(button);
        }
      </script>
      """;

  private static final String COVERED_PAGE =
      """
      <button id="under">Under</button>
      <div style="position: fixed; top: 0; left: 0; width: 100%; height: 100%"></div>
      """;

  private static final String REMOVE_PAGE =
      """
      <button id="gone" onclick="this.remove()">Gone</button>
      <button id="stay">Stay</button>
      """;

  private static final String FORM_PAGE =
      """
      <form id="search" action="/submitted" method="post">
        <input type="text" name="q">
        <button>Search</button>
      </form>
      """;

  private static final String REVEAL_FORM_PAGE =
      """
      <button id="show" onclick="
        var f = document.createElement('form');
        f.id = 'late'; f.method = 'post'; f.action = '/submitted';
        var i = document.createElement('input');
        i.name = 'late'; i.type = 'text'; f.appendChild(i);
        var b = document.createElement('button');
        b.textContent = 'Go late'; f.appendChild(b);
        document.body.appendChild(f);">Show form</button>
      """;

  private static final String SUBMITTED_PAGE = "<p id=\"done\">Submitted</p>";

  private HttpServer server;
  private List<String> bodies;
  private List<String> hits;
  private List<String> queries;
  private List<CrawlEvent> events;
  private PlaywrightBrowser browser;
  private CrawlerWorker worker;

  @BeforeEach
  void setUp() throws IOException {
    hits = new CopyOnWriteArrayList<>();
    bodies = new CopyOnWriteArrayList<>();
    queries = new CopyOnWriteArrayList<>();
    events = new ArrayList<>();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          String path = exchange.getRequestURI().getPath();
          hits.add(path);
          if (path.equals("/p")) {
            queries.add(String.valueOf(exchange.getRequestURI().getRawQuery()));
            respond(exchange, "text/html", HOME_PAGE);
          } else if (path.equals("/redir")) {
            exchange.getResponseHeaders().set("Location", "/");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
          } else if (path.equals("/form")) {
            respond(exchange, "text/html", FORM_PAGE);
          } else if (path.equals("/reveal")) {
            respond(exchange, "text/html", REVEAL_FORM_PAGE);
          } else if (path.equals("/submitted")) {
            bodies.add(
                new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, "text/html", SUBMITTED_PAGE);
          } else if (path.equals("/remove")) {
            respond(exchange, "text/html", REMOVE_PAGE);
          } else if (path.startsWith("/api/")) {
            respond(exchange, "application/json", "[]");
          } else if (path.equals("/covered")) {
            respond(exchange, "text/html", COVERED_PAGE);
          } else {
            respond(exchange, "text/html", HOME_PAGE);
          }
        });
    server.start();

    BrowserConfig config =
        BrowserConfig.defaults()
            .withClickableSelectors(List.of("button"))
            .withClickTimeout(Duration.ofMillis(500));
    browser = new PlaywrightBrowser(config);
    worker = new CrawlerWorker(browser);
  }

  @AfterEach
  void tearDown() {
    worker.close();
    server.stop(0);
  }

  private String baseUrl() {
    return "http://127.0.0.1:" + server.getAddress().getPort() + "/";
  }

  private static void respond(HttpExchange exchange, String contentType, String body)
      throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=UTF-8");
    exchange.sendResponseHeaders(200, bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }

  private BrowserObservation openQuietly(String url) {
    return worker.open(url, event -> {});
  }

  private ElementTarget target(String text) {
    return browser.observe().interactionCandidates().stream()
        .filter(candidate -> candidate.expectedText().equals(text))
        .findFirst()
        .orElseThrow();
  }

  private static CrawlTask task(String pageUrl, ElementTarget action) {
    return new ClickTask(pageUrl, action, 0);
  }

  private void run(CrawlTask task, ReplayPath path) {
    worker.execute(task, path, events::add);
  }

  private <T extends CrawlEvent> T only(Class<T> type) {
    List<T> matching = events.stream().filter(type::isInstance).map(type::cast).toList();
    assertEquals(1, matching.size(), "events: " + events);
    return matching.get(0);
  }

  private List<String> eventTypes() {
    return events.stream().map(event -> event.getClass().getSimpleName()).toList();
  }

  private static List<String> urlsOf(CrawlEvent.RequestsCaptured event) {
    return event.requests().stream().map(CapturedRequest::url).toList();
  }

  private ErrorKind failureKind() {
    return only(CrawlEvent.TaskFailed.class).error().kind();
  }

  private record Fixture(
      ElementTarget go, ElementTarget alpha, ElementTarget beta, ElementTarget gamma) {}

  private Fixture exploreHomePage() {
    browser.navigate(baseUrl());
    ElementTarget go = target("Go");
    ElementTarget alpha = target("Alpha");
    browser.click(alpha);
    ElementTarget beta = target("Beta");
    browser.click(beta);
    ElementTarget gamma = target("Gamma");
    return new Fixture(go, alpha, beta, gamma);
  }

  private ReplayPath homePath(ElementTarget... actions) {
    return new ReplayPath(baseUrl(), List.of(actions));
  }

  private CrawlTask homeTask(ElementTarget action) {
    return task(baseUrl(), action);
  }

  @Nested
  class Open {

    @Test
    void shouldReturnObservationOfRootUrl() {
      var observation = openQuietly(baseUrl());

      assertEquals(baseUrl(), observation.url());
      assertFalse(observation.interactionCandidates().isEmpty());
    }

    @Test
    void shouldEmitPageRequestsOfTheFirstLoad() {
      worker.open(baseUrl(), events::add);

      var captured = only(CrawlEvent.PageRequestsCaptured.class);
      assertEquals(baseUrl(), captured.pageUrl());
      assertEquals(
          List.of(baseUrl()), captured.requests().stream().map(CapturedRequest::url).toList());
    }

    @Test
    void shouldRememberOpenedPageSoFirstTaskSkipsReload() {
      var observation = openQuietly(baseUrl());
      var go =
          observation.interactionCandidates().stream()
              .filter(candidate -> candidate.expectedText().equals("Go"))
              .findFirst()
              .orElseThrow();
      hits.clear();

      run(homeTask(go), homePath());

      assertTrue(only(CrawlEvent.TaskFinished.class).reachedWithoutReload());
      assertFalse(hits.contains("/"));
    }
  }

  @Nested
  class Success {

    @Test
    void shouldEmitEventsInOrder() {
      Fixture app = exploreHomePage();

      run(homeTask(app.go()), homePath());

      assertEquals(
          List.of("PageRequestsCaptured", "RequestsCaptured", "TaskFinished"), eventTypes());
    }

    @Test
    void shouldAttributeRequestsOfTheTargetClick() {
      Fixture app = exploreHomePage();

      run(homeTask(app.go()), homePath());

      assertEquals(List.of(baseUrl() + "api/go"), urlsOf(only(CrawlEvent.RequestsCaptured.class)));
    }

    @Test
    void shouldEmitEmptyRequestsEventWhenClickSendsNothing() {
      openQuietly(baseUrl());

      run(homeTask(target("Quiet")), homePath());

      assertEquals(List.of(), only(CrawlEvent.RequestsCaptured.class).requests());
    }

    @Test
    void shouldReplayPrerequisitesPassively() {
      Fixture app = exploreHomePage();
      hits.clear();

      run(homeTask(app.gamma()), homePath(app.alpha(), app.beta()));

      assertTrue(hits.contains("/api/a"));
      assertTrue(hits.contains("/api/b"));
      assertEquals(List.of(baseUrl() + "api/c"), urlsOf(only(CrawlEvent.RequestsCaptured.class)));
    }

    @Test
    void shouldReportReloadOnFirstTask() {
      Fixture app = exploreHomePage();

      run(homeTask(app.go()), homePath());

      assertFalse(only(CrawlEvent.TaskFinished.class).reachedWithoutReload());
    }

    @Test
    void shouldSkipReloadWhenPageIsUnchanged() {
      Fixture app = exploreHomePage();
      run(homeTask(app.go()), homePath());
      events.clear();
      hits.clear();

      run(homeTask(app.go()), homePath());

      assertTrue(only(CrawlEvent.TaskFinished.class).reachedWithoutReload());
      assertFalse(hits.contains("/"));
    }

    @Test
    void shouldEmitPageRequestsWhenThePageIsReloaded() {
      Fixture app = exploreHomePage();

      run(homeTask(app.go()), homePath());

      var captured = only(CrawlEvent.PageRequestsCaptured.class);
      assertEquals(baseUrl(), captured.pageUrl());
      assertEquals(
          List.of(baseUrl()), captured.requests().stream().map(CapturedRequest::url).toList());
    }

    @Test
    void shouldNotEmitPageRequestsWhenReloadIsSkipped() {
      Fixture app = exploreHomePage();
      run(homeTask(app.go()), homePath());
      events.clear();

      run(homeTask(app.go()), homePath());

      assertTrue(events.stream().noneMatch(CrawlEvent.PageRequestsCaptured.class::isInstance));
    }

    @Test
    void shouldClickWithoutReloadWhenTargetStillVisibleAfterRevealedComponents() {
      openQuietly(baseUrl());
      ElementTarget alpha = target("Alpha");
      ElementTarget go = target("Go");
      run(homeTask(alpha), homePath());
      events.clear();
      hits.clear();

      run(homeTask(go), homePath());

      assertTrue(only(CrawlEvent.TaskFinished.class).reachedWithoutReload());
      assertFalse(hits.contains("/"));
    }

    @Test
    void shouldReplayOnlyMissingPrerequisitesWithoutReload() {
      Fixture app = exploreHomePage();
      openQuietly(baseUrl());
      hits.clear();

      run(homeTask(app.beta()), homePath(app.alpha()));

      assertTrue(only(CrawlEvent.TaskFinished.class).reachedWithoutReload());
      assertFalse(hits.contains("/"));
    }
  }

  @Nested
  class RevealedComponents {

    @Test
    void shouldEmitOnlyNewCandidates() {
      openQuietly(baseUrl());
      ElementTarget alpha = target("Alpha");

      run(homeTask(alpha), homePath());

      assertEquals(List.of("RequestsCaptured", "ComponentsRevealed", "TaskFinished"), eventTypes());
      var revealed = only(CrawlEvent.ComponentsRevealed.class);
      assertEquals(baseUrl(), revealed.pageUrl());
      assertEquals(
          List.of("Beta"), revealed.revealed().stream().map(ElementTarget::expectedText).toList());
    }

    @Test
    void shouldNotEmitWhenNothingNew() {
      Fixture app = exploreHomePage();

      run(homeTask(app.go()), homePath());

      assertTrue(events.stream().noneMatch(CrawlEvent.ComponentsRevealed.class::isInstance));
    }
  }

  @Nested
  class Navigation {

    @Test
    void shouldEmitNavigationAndPageObservedWhenUrlChanges() {
      openQuietly(baseUrl());
      ElementTarget link = target("Leave");

      run(homeTask(link), homePath());

      assertEquals(
          List.of("RequestsCaptured", "NavigationOccurred", "PageObserved", "TaskFinished"),
          eventTypes());
      var navigation = only(CrawlEvent.NavigationOccurred.class);
      assertEquals(baseUrl(), navigation.fromUrl());
      assertEquals(baseUrl() + "covered", navigation.toUrl());
      var page = only(CrawlEvent.PageObserved.class);
      assertEquals(baseUrl() + "covered", page.url());
      assertTrue(
          page.candidates().stream()
              .anyMatch(candidate -> candidate.expectedText().equals("Under")));
    }

    @Test
    void shouldReloadAfterNavigation() {
      openQuietly(baseUrl());
      ElementTarget go = target("Go");
      run(homeTask(target("Leave")), homePath());
      events.clear();
      hits.clear();

      run(homeTask(go), homePath());

      assertFalse(only(CrawlEvent.TaskFinished.class).reachedWithoutReload());
      assertTrue(hits.contains("/"));
    }
  }

  @Nested
  class PrerequisiteThatNavigates {

    @Test
    void shouldClickTargetOnThePageTheLinkLeadsTo() {
      openQuietly(baseUrl());
      ElementTarget next = target("Next");
      openQuietly(baseUrl() + "remove");
      ElementTarget stay = target("Stay");

      run(task(baseUrl(), stay), homePath(next));

      assertEquals(
          List.of("PageRequestsCaptured", "RequestsCaptured", "TaskFinished"), eventTypes());
    }
  }

  @Nested
  class RawUrls {

    @Test
    void shouldReloadWithTheQueryValuesOfTheReplayPath() {
      openQuietly(baseUrl());
      ElementTarget quiet = target("Quiet");
      String url = baseUrl() + "p?x=1";

      run(task(url, quiet), new ReplayPath(url, List.of()));

      assertEquals(List.of("x=1"), queries);
      assertEquals(
          List.of("PageRequestsCaptured", "RequestsCaptured", "TaskFinished"), eventTypes());
    }

    @Test
    void shouldReportRevealedComponentsAtTheCurrentUrl() {
      String url = baseUrl() + "p?x=1";
      openQuietly(url);
      ElementTarget alpha = target("Alpha");

      run(task(url, alpha), new ReplayPath(url, List.of()));

      assertEquals(url, only(CrawlEvent.ComponentsRevealed.class).pageUrl());
    }
  }

  @Nested
  class Redirects {

    @Test
    void shouldNotReportNavigationWhenLoadRedirectsAndTheClickStaysOnThePage() {
      openQuietly(baseUrl());
      ElementTarget quiet = target("Quiet");
      String redirecting = baseUrl() + "redir";

      run(task(redirecting, quiet), new ReplayPath(redirecting, List.of()));

      assertEquals(
          List.of("PageRequestsCaptured", "RequestsCaptured", "TaskFinished"), eventTypes());
    }
  }

  @Nested
  class HiddenCandidates {

    @Test
    void shouldClickWithoutReloadWhenTargetStillVisibleAfterRemovedCandidate() {
      String url = baseUrl() + "remove";
      openQuietly(url);
      ElementTarget gone = target("Gone");
      ElementTarget stay = target("Stay");
      run(task(url, gone), new ReplayPath(url, List.of()));
      events.clear();
      hits.clear();

      run(task(url, stay), new ReplayPath(url, List.of()));

      assertTrue(only(CrawlEvent.TaskFinished.class).reachedWithoutReload());
      assertFalse(hits.contains("/remove"));
    }
  }

  @Nested
  class NavigateFailure {

    @Test
    void shouldFailWithUnexpectedBrowserError() {
      openQuietly(baseUrl());
      ElementTarget quiet = target("Quiet");

      run(homeTask(quiet), new ReplayPath("wrong_url", List.of()));

      assertEquals(ErrorKind.UNEXPECTED_BROWSER_ERROR, failureKind());
    }
  }

  @Nested
  class TargetNotFound {

    private final ElementTarget missing = new ElementTarget("#missing", "missing", "Nope");

    @Test
    void shouldFailWithTargetNotClickable() {
      exploreHomePage();

      run(homeTask(missing), homePath());

      assertEquals(ErrorKind.TARGET_NOT_CLICKABLE, failureKind());
    }

    @Test
    void shouldEmitOnlyTaskFailed() {
      exploreHomePage();

      run(homeTask(missing), homePath());

      assertEquals(List.of("PageRequestsCaptured", "TaskFailed"), eventTypes());
    }

    @Test
    void shouldReportTheFailedTask() {
      exploreHomePage();
      CrawlTask failing = homeTask(missing);

      run(failing, homePath());

      assertEquals(failing, only(CrawlEvent.TaskFailed.class).task());
      assertFalse(only(CrawlEvent.TaskFailed.class).error().message().isBlank());
    }

    @Test
    void shouldNotReloadAndRetry() {
      Fixture app = exploreHomePage();
      run(homeTask(app.go()), homePath());
      events.clear();
      hits.clear();

      run(homeTask(missing), homePath());

      assertEquals(ErrorKind.TARGET_NOT_CLICKABLE, failureKind());
      assertFalse(hits.contains("/"));
    }

    @Test
    void shouldReachFromScratchAfterFailure() {
      Fixture app = exploreHomePage();
      run(homeTask(missing), homePath());
      events.clear();

      run(homeTask(app.go()), homePath());

      assertFalse(only(CrawlEvent.TaskFinished.class).reachedWithoutReload());
    }
  }

  @Nested
  class PrerequisiteFailure {

    @Test
    void shouldFailWithPrerequisiteFailed() {
      Fixture app = exploreHomePage();
      var missing = new ElementTarget("#missing", "missing", "Nope");

      run(homeTask(app.go()), homePath(missing));

      assertEquals(ErrorKind.PREREQUISITE_FAILED, failureKind());
      assertFalse(only(CrawlEvent.TaskFailed.class).error().message().isBlank());
    }

    @Test
    void shouldNotClickTarget() {
      Fixture app = exploreHomePage();
      var missing = new ElementTarget("#missing", "missing", "Nope");
      hits.clear();

      run(homeTask(app.go()), homePath(missing));

      assertFalse(hits.contains("/api/go"));
      assertEquals(List.of("PageRequestsCaptured", "TaskFailed"), eventTypes());
    }
  }

  @Nested
  class ClickTimeout {

    @Test
    void shouldFailWithClickTimeoutWhenTargetIsCovered() {
      String covered = baseUrl() + "covered";
      openQuietly(covered);
      ElementTarget under = target("Under");

      run(task(covered, under), new ReplayPath(covered, List.of()));

      assertEquals(ErrorKind.CLICK_TIMEOUT, failureKind());
    }

    @Test
    void shouldNotLoadThePageAgainAfterTimeout() {
      String covered = baseUrl() + "covered";
      openQuietly(covered);
      ElementTarget under = target("Under");
      hits.clear();

      run(task(covered, under), new ReplayPath(covered, List.of()));

      assertFalse(hits.contains("/covered"));
    }

    @Test
    void shouldReloadForTheNextTaskAfterTimeout() {
      String covered = baseUrl() + "covered";
      openQuietly(covered);
      ElementTarget under = target("Under");
      run(task(covered, under), new ReplayPath(covered, List.of()));
      events.clear();
      hits.clear();

      run(task(covered, under), new ReplayPath(covered, List.of()));

      assertEquals(1, hits.stream().filter("/covered"::equals).count());
      assertEquals(ErrorKind.CLICK_TIMEOUT, failureKind());
    }
  }

  @Nested
  class Submit {

    private String formUrl() {
      return baseUrl() + "form";
    }

    private SubmitTask submitTask(String pageUrl, FormTarget form) {
      return new SubmitTask(pageUrl, form, null, 1);
    }

    private FormTarget formOnPage(String url) {
      browser.navigate(url);
      return browser.discoverForms().getFirst();
    }

    @Test
    void shouldSendGeneratedValues() {
      FormTarget form = formOnPage(formUrl());

      run(submitTask(formUrl(), form), new ReplayPath(formUrl(), List.of()));

      assertEquals(List.of("q=test"), bodies);
    }

    @Test
    void shouldEmitRequestsAndNavigationToTheResultPage() {
      FormTarget form = formOnPage(formUrl());

      run(submitTask(formUrl(), form), new ReplayPath(formUrl(), List.of()));

      assertEquals(
          List.of(
              "PageRequestsCaptured",
              "RequestsCaptured",
              "NavigationOccurred",
              "PageObserved",
              "TaskFinished"),
          eventTypes());
      var navigation = only(CrawlEvent.NavigationOccurred.class);
      assertEquals(formUrl(), navigation.fromUrl());
      assertEquals(baseUrl() + "submitted", navigation.toUrl());
      assertTrue(
          only(CrawlEvent.RequestsCaptured.class).requests().stream()
              .anyMatch(r -> r.method().equals("POST") && r.url().endsWith("/submitted")));
    }

    @Test
    void shouldFinishWithoutReloadWhenAlreadyOnTheForm() {
      FormTarget form = formOnPage(formUrl());
      openQuietly(formUrl());

      run(submitTask(formUrl(), form), new ReplayPath(formUrl(), List.of()));

      assertTrue(only(CrawlEvent.TaskFinished.class).reachedWithoutReload());
      assertTrue(events.stream().noneMatch(CrawlEvent.PageRequestsCaptured.class::isInstance));
    }

    @Test
    void shouldReloadWhenWorkerIsOnAnotherPage() {
      FormTarget form = formOnPage(formUrl());
      openQuietly(baseUrl());

      run(submitTask(formUrl(), form), new ReplayPath(formUrl(), List.of()));

      assertFalse(only(CrawlEvent.TaskFinished.class).reachedWithoutReload());
      assertEquals(List.of("q=test"), bodies);
    }

    @Test
    void shouldReloadAfterSubmitBecauseTheFormIsFilled() {
      FormTarget form = formOnPage(formUrl());
      openQuietly(formUrl());
      run(submitTask(formUrl(), form), new ReplayPath(formUrl(), List.of()));
      events.clear();

      run(submitTask(formUrl(), form), new ReplayPath(formUrl(), List.of()));

      assertFalse(only(CrawlEvent.TaskFinished.class).reachedWithoutReload());
      assertEquals(List.of("q=test", "q=test"), bodies);
    }

    @Test
    void shouldClickRevealingElementBeforeSubmitting() {
      String revealUrl = baseUrl() + "reveal";
      browser.navigate(revealUrl);
      ElementTarget show = target("Show form");
      browser.click(show);
      FormTarget form = browser.discoverForms().getFirst();
      var task = new SubmitTask(revealUrl, form, new ClickTask(revealUrl, show, 0), 1);

      run(task, new ReplayPath(revealUrl, List.of(show)));

      assertEquals(List.of("late=test"), bodies);
      assertEquals(baseUrl() + "submitted", only(CrawlEvent.NavigationOccurred.class).toUrl());
    }

    @Test
    void shouldFailWhenFormIsNotOnThePage() {
      FormTarget form = formOnPage(formUrl());

      run(submitTask(baseUrl(), form), new ReplayPath(baseUrl(), List.of()));

      assertEquals(ErrorKind.TARGET_NOT_CLICKABLE, failureKind());
      assertTrue(bodies.isEmpty());
    }

    @Test
    void shouldFailWhenPathToTheFormCannotBeReplayed() {
      FormTarget form = formOnPage(formUrl());
      ElementTarget missing = new ElementTarget("#nope", "nope", "Nope");

      run(submitTask(formUrl(), form), new ReplayPath(formUrl(), List.of(missing)));

      assertEquals(ErrorKind.PREREQUISITE_FAILED, failureKind());
    }
  }

  @Nested
  class Constructor {

    @Test
    void shouldRejectNullBrowser() {
      assertThrows(IllegalArgumentException.class, () -> new CrawlerWorker(null));
    }
  }
}
