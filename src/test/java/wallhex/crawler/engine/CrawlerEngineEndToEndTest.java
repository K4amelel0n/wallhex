package wallhex.crawler.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.graph.ReplayPlan;
import wallhex.crawler.model.BrowserConfig;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.CrawlResult;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.CrawlingConfig;
import wallhex.crawler.model.ExecutionResult;
import wallhex.crawler.model.TaskRequest;
import wallhex.crawler.policy.CrawlingPolicy;
import wallhex.crawler.worker.CrawlerWorker;
import wallhex.crawler.worker.TaskExecutor;

class CrawlerEngineEndToEndTest {

  private static final String ADD_BUTTON =
      """
      <script>
        function addButton(id, label, handler) {
          if (document.getElementById(id)) return;
          var button = document.createElement('button');
          button.id = id;
          button.textContent = label;
          button.onclick = handler;
          document.body.appendChild(button);
        }
      </script>
      """;

  private static final String HOME_PAGE =
      ADD_BUTTON
          + """
          <a href="/products">Products</a>
          <button id="load" onclick="fetch('/api/items')">Load</button>
          <button id="menu" onclick="addButton('settings', 'Settings', function () { fetch('/api/settings'); })">Open menu</button>
          """;

  private static final String PRODUCTS_PAGE =
      ADD_BUTTON
          + """
          <a href="/">Home</a>
          <button id="expand" onclick="addButton('buy', 'Buy', function () { fetch('/api/buy', {method: 'POST', body: 'id=1'}); })">Expand</button>
          """;

  private HttpServer server;
  private List<ReplayPlan> plans;
  private CrawlerWorker worker;

  @BeforeEach
  void setUp() throws IOException {
    plans = new ArrayList<>();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          String path = exchange.getRequestURI().getPath();
          if (path.startsWith("/api/")) {
            respond(exchange, "application/json", "[]");
          } else if (path.equals("/products")) {
            respond(exchange, "text/html", PRODUCTS_PAGE);
          } else {
            respond(exchange, "text/html", HOME_PAGE);
          }
        });
    server.start();

    BrowserConfig config = BrowserConfig.defaults().withClickTimeout(Duration.ofSeconds(2));
    worker = new CrawlerWorker(new PlaywrightBrowser(config));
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

  private CrawlResult crawl() {
    TaskExecutor recording =
        new TaskExecutor() {
          @Override
          public BrowserObservation open(String url) {
            return worker.open(url);
          }

          @Override
          public ExecutionResult execute(CrawlTask task, ReplayPlan plan) {
            plans.add(plan);
            return worker.execute(task, plan);
          }

          @Override
          public void close() {}
        };
    var policy = new CrawlingPolicy(CrawlingConfig.forRoot(baseUrl()));
    return new CrawlerEngine(recording, policy, baseUrl()).crawl();
  }

  private static boolean captured(CrawlResult result, String path, String actionText) {
    return result.requests().stream()
        .filter(entry -> entry.request().url().endsWith(path))
        .map(TaskRequest::task)
        .anyMatch(task -> task.action().expectedText().equals(actionText));
  }

  @Test
  void shouldDiscoverApplicationStatesWithoutEndlessReenqueueing() {
    var result = crawl();

    assertEquals(4, result.graph().stateCount());
    assertEquals(12, result.counters().executedTasks());
    assertEquals(0, result.counters().failedTasks());
  }

  @Test
  void shouldCollectRequestsOfButtonsWithTheirTasks() {
    var result = crawl();

    assertTrue(captured(result, "/api/items", "Load"));
    assertTrue(captured(result, "/api/settings", "Settings"));
    assertTrue(captured(result, "/api/buy", "Buy"));
    assertTrue(
        result.requests().stream()
            .anyMatch(
                entry ->
                    entry.request().url().endsWith("/api/buy")
                        && entry.request().method().equals("POST")));
  }

  @Test
  void shouldReplayMultiStepStateFromRoot() {
    crawl();

    assertTrue(
        plans.stream()
            .anyMatch(
                plan ->
                    plan.startUrl().equals(baseUrl())
                        && plan.actions().size() == 1
                        && plan.actions().get(0).expectedText().equals("Open menu")));
  }

  @Test
  void shouldReplayStateBehindUrlChangeFromThatUrl() {
    crawl();

    assertTrue(
        plans.stream()
            .anyMatch(
                plan ->
                    plan.startUrl().endsWith("/products")
                        && plan.actions().size() == 1
                        && plan.actions().get(0).expectedText().equals("Expand")));
  }

  @Test
  void shouldAvoidReloadsWhenSourceStateIsCurrent() {
    var result = crawl();

    assertTrue(result.counters().reloadsAvoided() > 0);
  }
}
