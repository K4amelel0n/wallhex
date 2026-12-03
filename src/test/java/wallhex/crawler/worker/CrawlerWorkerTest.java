package wallhex.crawler.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.graph.ReplayPlan;
import wallhex.crawler.graph.StateFingerprint;
import wallhex.crawler.model.BrowserConfig;
import wallhex.crawler.model.CapturedRequest;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ElementTarget;
import wallhex.crawler.model.ErrorKind;
import wallhex.crawler.model.ExecutionError;
import wallhex.crawler.model.ExecutionResult;

class CrawlerWorkerTest {

  private static final String HOME_PAGE =
      """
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

  private HttpServer server;
  private List<String> hits;
  private PlaywrightBrowser browser;
  private CrawlerWorker worker;

  @BeforeEach
  void setUp() throws IOException {
    hits = new CopyOnWriteArrayList<>();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          String path = exchange.getRequestURI().getPath();
          hits.add(path);
          if (path.startsWith("/api/")) {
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

  private StateFingerprint currentFingerprint() {
    return new StateFingerprint(browser.observe());
  }

  private ElementTarget target(String text) {
    return browser.observe().interactionCandidates().stream()
        .filter(candidate -> candidate.expectedText().equals(text))
        .findFirst()
        .orElseThrow();
  }

  private static CrawlTask task(StateFingerprint source, ElementTarget action) {
    return new CrawlTask(source, action, 0);
  }

  private static List<String> urlsOf(ExecutionResult.Success success) {
    return success.actionResult().requests().stream().map(CapturedRequest::url).toList();
  }

  // Facts about the test application, read through the same browser the worker will own.
  private record Fixture(
      StateFingerprint home,
      StateFingerprint afterAlphaBeta,
      ElementTarget go,
      ElementTarget alpha,
      ElementTarget beta,
      ElementTarget gamma) {}

  private Fixture exploreHomePage() {
    browser.navigate(baseUrl());
    StateFingerprint home = currentFingerprint();
    ElementTarget go = target("Go");
    ElementTarget alpha = target("Alpha");
    browser.click(alpha);
    ElementTarget beta = target("Beta");
    browser.click(beta);
    StateFingerprint afterAlphaBeta = currentFingerprint();
    ElementTarget gamma = target("Gamma");
    return new Fixture(home, afterAlphaBeta, go, alpha, beta, gamma);
  }

  private ReplayPlan rootPlan(Fixture fixture, ElementTarget... actions) {
    return new ReplayPlan(fixture.home(), baseUrl(), List.of(actions));
  }

  @Nested
  class Open {

    @Test
    void shouldReturnObservationOfRootUrl() {
      var observation = worker.open(baseUrl());

      assertEquals(baseUrl(), observation.url());
      assertFalse(observation.interactionCandidates().isEmpty());
    }

    @Test
    void shouldRememberOpenedPageAsCurrentState() {
      var observation = worker.open(baseUrl());
      var home = new StateFingerprint(observation);
      var go =
          observation.interactionCandidates().stream()
              .filter(candidate -> candidate.expectedText().equals("Go"))
              .findFirst()
              .orElseThrow();
      hits.clear();

      var result = worker.execute(task(home, go), new ReplayPlan(home, baseUrl(), List.of()));

      var success = assertInstanceOf(ExecutionResult.Success.class, result);
      assertTrue(success.reachedWithoutReload());
      assertFalse(hits.contains("/"));
    }
  }

  @Nested
  class Success {

    @Test
    void shouldClickTargetAndReturnObservation() {
      Fixture app = exploreHomePage();

      ExecutionResult result = worker.execute(task(app.home(), app.go()), rootPlan(app));

      var success = assertInstanceOf(ExecutionResult.Success.class, result);
      assertEquals(baseUrl(), success.observation().url());
      assertEquals(List.of(baseUrl() + "api/go"), urlsOf(success));
    }

    @Test
    void shouldReplayTwoStepPathBeforeFinalClick() {
      Fixture app = exploreHomePage();
      hits.clear();

      ExecutionResult result =
          worker.execute(
              task(app.afterAlphaBeta(), app.gamma()), rootPlan(app, app.alpha(), app.beta()));

      assertInstanceOf(ExecutionResult.Success.class, result);
      assertTrue(hits.contains("/api/a"));
      assertTrue(hits.contains("/api/b"));
      assertTrue(hits.contains("/api/c"));
    }

    @Test
    void shouldReturnOnlyRequestsOfFinalClick() {
      Fixture app = exploreHomePage();

      ExecutionResult result =
          worker.execute(
              task(app.afterAlphaBeta(), app.gamma()), rootPlan(app, app.alpha(), app.beta()));

      var success = assertInstanceOf(ExecutionResult.Success.class, result);
      assertEquals(List.of(baseUrl() + "api/c"), urlsOf(success));
    }

    @Test
    void shouldReportReloadOnFirstTask() {
      Fixture app = exploreHomePage();

      ExecutionResult result = worker.execute(task(app.home(), app.go()), rootPlan(app));

      var success = assertInstanceOf(ExecutionResult.Success.class, result);
      assertFalse(success.reachedWithoutReload());
    }

    @Test
    void shouldSkipReloadWhenSourceStateIsCurrent() {
      Fixture app = exploreHomePage();
      worker.execute(task(app.home(), app.go()), rootPlan(app));
      hits.clear();

      ExecutionResult result = worker.execute(task(app.home(), app.go()), rootPlan(app));

      var success = assertInstanceOf(ExecutionResult.Success.class, result);
      assertTrue(success.reachedWithoutReload());
      assertFalse(hits.contains("/"));
    }
  }

  @Nested
  class TargetNotFound {

    private final ElementTarget missing = new ElementTarget("#missing", "missing", "Nope");

    @Test
    void shouldFailWithTargetNotClickable() {
      Fixture app = exploreHomePage();

      ExecutionResult result = worker.execute(task(app.home(), missing), rootPlan(app));

      var failure = assertInstanceOf(ExecutionResult.Failure.class, result);
      assertEquals(ErrorKind.TARGET_NOT_CLICKABLE, failure.error().kind());
    }

    @Test
    void shouldReportTheFailedTask() {
      Fixture app = exploreHomePage();
      CrawlTask failing = task(app.home(), missing);

      ExecutionResult result = worker.execute(failing, rootPlan(app));

      var failure = assertInstanceOf(ExecutionResult.Failure.class, result);
      assertEquals(failing, failure.error().task());
    }

    @Test
    void shouldReachOnceAndRetryWhenDirectClickFails() {
      Fixture app = exploreHomePage();
      worker.execute(task(app.home(), app.go()), rootPlan(app));
      hits.clear();

      ExecutionResult result = worker.execute(task(app.home(), missing), rootPlan(app));

      var failure = assertInstanceOf(ExecutionResult.Failure.class, result);
      assertEquals(ErrorKind.TARGET_NOT_CLICKABLE, failure.error().kind());
      assertEquals(1, hits.stream().filter("/"::equals).count());
    }

    @Test
    void shouldReachFromScratchAfterFailure() {
      Fixture app = exploreHomePage();
      worker.execute(task(app.home(), missing), rootPlan(app));

      ExecutionResult result = worker.execute(task(app.home(), app.go()), rootPlan(app));

      var success = assertInstanceOf(ExecutionResult.Success.class, result);
      assertFalse(success.reachedWithoutReload());
    }
  }

  @Nested
  class SourceStateMismatch {

    private StateFingerprint unreachable() {
      return new StateFingerprint(baseUrl(), Set.of("#nothing"));
    }

    @Test
    void shouldFailWithSourceStateMismatch() {
      Fixture app = exploreHomePage();

      ExecutionResult result = worker.execute(task(unreachable(), app.go()), rootPlan(app));

      var failure = assertInstanceOf(ExecutionResult.Failure.class, result);
      assertEquals(ErrorKind.SOURCE_STATE_MISMATCH, failure.error().kind());
    }

    @Test
    void shouldNotClickTarget() {
      Fixture app = exploreHomePage();

      worker.execute(task(unreachable(), app.go()), rootPlan(app));

      assertFalse(hits.contains("/api/go"));
    }
  }

  @Nested
  class EntryNotAddressable {

    @Test
    void shouldFailWhenUrlDoesNotReproduceEntryState() {
      Fixture app = exploreHomePage();
      // Loading the home URL gives the plain home state, not the state after Alpha and Beta.
      ReplayPlan plan = new ReplayPlan(app.afterAlphaBeta(), baseUrl(), List.of());

      ExecutionResult result = worker.execute(task(app.afterAlphaBeta(), app.gamma()), plan);

      var failure = assertInstanceOf(ExecutionResult.Failure.class, result);
      assertEquals(ErrorKind.ENTRY_NOT_ADDRESSABLE, failure.error().kind());
    }

    @Test
    void shouldNotReplayOrClickAfterFailedEntry() {
      Fixture app = exploreHomePage();
      hits.clear();
      ReplayPlan plan = new ReplayPlan(app.afterAlphaBeta(), baseUrl(), List.of(app.alpha()));

      worker.execute(task(app.afterAlphaBeta(), app.gamma()), plan);

      assertFalse(hits.contains("/api/a"));
      assertFalse(hits.contains("/api/c"));
    }
  }

  @Nested
  class ClickTimeout {

    @Test
    void shouldFailWithClickTimeoutWhenTargetIsCovered() {
      browser.navigate(baseUrl() + "covered");
      StateFingerprint covered = currentFingerprint();
      ElementTarget under = target("Under");
      ReplayPlan plan = new ReplayPlan(covered, baseUrl() + "covered", List.of());

      ExecutionResult result = worker.execute(task(covered, under), plan);

      var failure = assertInstanceOf(ExecutionResult.Failure.class, result);
      assertEquals(ErrorKind.CLICK_TIMEOUT, failure.error().kind());
    }
  }

  @Nested
  class Constructor {

    @Test
    void shouldRejectNullBrowser() {
      assertThrows(IllegalArgumentException.class, () -> new CrawlerWorker(null));
    }
  }

  @Nested
  class ErrorMessage {

    @Test
    void shouldNotBeBlankForFailures() {
      Fixture app = exploreHomePage();

      ExecutionResult result =
          worker.execute(
              task(app.home(), new ElementTarget("#missing", "missing", "Nope")), rootPlan(app));

      ExecutionError error = assertInstanceOf(ExecutionResult.Failure.class, result).error();
      assertFalse(error.message().isBlank());
    }
  }
}
