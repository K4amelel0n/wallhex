package wallhex.crawler.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.capture.TaskRequest;
import wallhex.crawler.config.BrowserConfig;
import wallhex.crawler.config.CrawlingConfig;
import wallhex.crawler.result.CrawlResult;
import wallhex.crawler.scheduling.CrawlingPolicy;
import wallhex.crawler.task.SubmitTask;
import wallhex.crawler.worker.CrawlerWorker;

class CrawlerEngineFormEndToEndTest {

  private static final String TOKEN = "tok-123";

  private static final String HOME_PAGE =
      """
      <form id="register" action="/register" method="post">
        <input type="hidden" name="token" value="tok-123">
        <input type="text" name="nick" required minlength="6" maxlength="8">
        <input type="email" name="mail" required>
        <input type="number" name="age" min="18" max="99">
        <select name="role">
          <option value="">Choose</option>
          <option value="user">User</option>
          <option value="admin">Admin</option>
        </select>
        <button>Register</button>
      </form>
      """;

  private static final String WELCOME_PAGE = "<h1 id=\"welcome\">Welcome</h1>";

  private HttpServer server;
  private List<Map<String, String>> accepted;
  private List<Map<String, String>> rejected;
  private CrawlerWorker worker;

  @BeforeEach
  void setUp() throws IOException {
    accepted = new CopyOnWriteArrayList<>();
    rejected = new CopyOnWriteArrayList<>();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          if (exchange.getRequestURI().getPath().equals("/register")
              && exchange.getRequestMethod().equals("POST")) {
            register(exchange);
          } else {
            respond(exchange, 200, HOME_PAGE);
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

  private void register(HttpExchange exchange) throws IOException {
    String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    Map<String, String> form = parse(body);
    if (isValid(form)) {
      accepted.add(form);
      respond(exchange, 200, WELCOME_PAGE);
    } else {
      rejected.add(form);
      respond(exchange, 400, "<h1>Invalid</h1>");
    }
  }

  private static Map<String, String> parse(String body) {
    Map<String, String> values = new HashMap<>();
    for (String pair : body.split("&")) {
      String[] parts = pair.split("=", 2);
      values.put(
          URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
          parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "");
    }
    return values;
  }

  private static boolean isValid(Map<String, String> form) {
    String nick = form.getOrDefault("nick", "");
    String age = form.getOrDefault("age", "");
    return TOKEN.equals(form.get("token"))
        && nick.length() >= 6
        && nick.length() <= 8
        && form.getOrDefault("mail", "").contains("@")
        && age.matches("\\d+")
        && Integer.parseInt(age) >= 18
        && Integer.parseInt(age) <= 99
        && List.of("user", "admin").contains(form.get("role"));
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
    exchange.sendResponseHeaders(status, bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }

  private String baseUrl() {
    return "http://127.0.0.1:" + server.getAddress().getPort() + "/";
  }

  private CrawlResult crawl() {
    var policy = new CrawlingPolicy(CrawlingConfig.forRoot(baseUrl()));
    return new CrawlerEngine(worker, policy, baseUrl()).crawl();
  }

  @Test
  void shouldFillTheFormWithValuesTheServerAccepts() {
    crawl();

    assertEquals(1, accepted.size());
    assertEquals(List.of(), rejected);
  }

  @Test
  void shouldKeepTheHiddenTokenAndUseConstrainedValues() {
    crawl();

    assertEquals(
        Map.of(
            "token", TOKEN,
            "nick", "testaa",
            "mail", "test@example.com",
            "age", "18",
            "role", "user"),
        accepted.getFirst());
  }

  @Test
  void shouldCaptureTheSubmitRequestWithItsTask() {
    var result = crawl();

    List<TaskRequest> posts =
        result.requests().stream()
            .filter(entry -> entry.request().method().equals("POST"))
            .toList();
    assertEquals(1, posts.size());
    assertTrue(posts.getFirst().task() instanceof SubmitTask);
    assertEquals(baseUrl() + "register", posts.getFirst().request().url());
    assertEquals(
        "token=tok-123&nick=testaa&mail=test%40example.com&age=18&role=user",
        posts.getFirst().request().body());
  }

  @Test
  void shouldRegisterThePageTheFormLeadsTo() {
    var result = crawl();

    assertTrue(result.graph().hasPage(baseUrl() + "register"));
    assertEquals(2, result.graph().pageCount());
  }

  @Test
  void shouldKeepTheFormForTheTestEngine() {
    var result = crawl();

    assertEquals(1, result.pageForms().size());
    assertEquals(baseUrl() + "register", result.pageForms().getFirst().form().action());
  }

  @Test
  void shouldNotFailAnyTask() {
    var result = crawl();

    assertEquals(0, result.counters().failedTasks());
  }
}
