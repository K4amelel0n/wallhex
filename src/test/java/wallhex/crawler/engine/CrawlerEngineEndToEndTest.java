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
import wallhex.crawler.browser.BrowserObservation;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.capture.TaskRequest;
import wallhex.crawler.config.BrowserConfig;
import wallhex.crawler.config.CrawlingConfig;
import wallhex.crawler.event.CrawlListener;
import wallhex.crawler.graph.ReplayPath;
import wallhex.crawler.result.CrawlResult;
import wallhex.crawler.scheduling.CrawlingPolicy;
import wallhex.crawler.task.ClickTask;
import wallhex.crawler.task.CrawlTask;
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
          <script>fetch('/api/boot');</script>
          """;

  private static final String PRODUCTS_PAGE =
      ADD_BUTTON
          + """
          <a href="/">Home</a>
          <button id="expand" onclick="addButton('buy', 'Buy', function () { fetch('/api/buy', {method: 'POST', body: 'id=1'}); })">Expand</button>
          """;

  private static final String LIST_PAGE =
      """
      <ul id="items"><li>Item 1</li></ul>
      <button id="next" onclick="
        fetch('/api/next');
        document.getElementById('items').innerHTML = '<li>Item 2</li>';
        document.getElementById('prev').style.display = 'inline';">Next page</button>
      <button id="prev" style="display: none" onclick="
        fetch('/api/prev');
        document.getElementById('items').innerHTML = '<li>Item 1</li>';">Previous page</button>
      """;

  private HttpServer server;
  private List<ReplayPath> plans;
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
          } else if (path.equals("/list")) {
            respond(exchange, "text/html", LIST_PAGE);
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
    return crawl(baseUrl());
  }

  private CrawlResult crawl(String rootUrl) {
    TaskExecutor recording =
        new TaskExecutor() {
          @Override
          public BrowserObservation open(String url, CrawlListener listener) {
            return worker.open(url, listener);
          }

          @Override
          public void execute(CrawlTask task, ReplayPath path, CrawlListener listener) {
            plans.add(path);
            worker.execute(task, path, listener);
          }

          @Override
          public void close() {}
        };
    var policy = new CrawlingPolicy(CrawlingConfig.forRoot(rootUrl));
    return new CrawlerEngine(recording, policy, rootUrl).crawl();
  }

  private static boolean captured(CrawlResult result, String path, String actionText) {
    return result.requests().stream()
        .filter(entry -> entry.request().url().endsWith(path))
        .map(TaskRequest::task)
        .anyMatch(task -> ((ClickTask) task).action().expectedText().equals(actionText));
  }

  @Test
  void shouldDiscoverApplicationPagesWithoutEndlessReenqueueing() {
    var result = crawl();

    assertEquals(2, result.graph().pageCount());
    assertEquals(7, result.counters().executedTasks());
    assertEquals(0, result.counters().failedTasks());
  }

  @Test
  void shouldCollectRequestsOfEachFirstPageLoadOnlyOnce() {
    var result = crawl();

    long bootRequests =
        result.pageRequests().stream()
            .filter(entry -> entry.request().url().endsWith("/api/boot"))
            .count();
    assertEquals(1, bootRequests);
    assertTrue(
        result.pageRequests().stream()
            .anyMatch(
                entry ->
                    entry.pageUrl().endsWith("/products")
                        && entry.request().url().endsWith("/products")));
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
  void shouldReplayPrerequisiteClickFromRoot() {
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
  void shouldReplayTaskBehindUrlChangeFromThatUrl() {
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
  void shouldAvoidReloadsWhenPageIsUnchanged() {
    var result = crawl();

    assertTrue(result.counters().reloadsAvoided() > 0);
  }

  @Test
  void shouldTerminateOnPaginationAndClickEachButtonOnce() {
    var result = crawl(baseUrl() + "list");

    assertEquals(1, result.graph().pageCount());
    assertEquals(2, result.counters().executedTasks());
    assertEquals(0, result.counters().failedTasks());
    assertEquals(1, capturedCount(result, "/api/next", "Next page"));
    assertEquals(1, capturedCount(result, "/api/prev", "Previous page"));
  }

  @Test
  void shouldReachPreviousPageThroughNextPage() {
    crawl(baseUrl() + "list");

    assertTrue(
        plans.stream()
            .anyMatch(
                path ->
                    path.actions().size() == 1
                        && path.actions().get(0).expectedText().equals("Next page")));
  }

  private static long capturedCount(CrawlResult result, String path, String actionText) {
    return result.requests().stream()
        .filter(entry -> entry.request().url().endsWith(path))
        .filter(entry -> ((ClickTask) entry.task()).action().expectedText().equals(actionText))
        .count();
  }
}
