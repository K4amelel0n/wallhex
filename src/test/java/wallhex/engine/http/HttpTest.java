package wallhex.engine.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Location;

public class HttpTest {

  private HttpServer server;
  private String base;
  private final List<Received> received = new CopyOnWriteArrayList<>();
  private final Http http = new Http(100);

  private record Received(
      String method, String rawPath, String rawQuery, Headers headers, String body) {}

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/", this::handle);
    server.start();
    base = "http://127.0.0.1:" + server.getAddress().getPort();
  }

  @AfterEach
  void stopServer() {
    server.stop(0);
    http.close();
  }

  private void handle(HttpExchange exchange) throws IOException {
    String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    received.add(
        new Received(
            exchange.getRequestMethod(),
            exchange.getRequestURI().getRawPath(),
            exchange.getRequestURI().getRawQuery(),
            exchange.getRequestHeaders(),
            body));
    if (exchange.getRequestURI().getPath().equals("/redirect")) {
      exchange.getResponseHeaders().add("Location", "/target");
      exchange.sendResponseHeaders(302, -1);
      exchange.close();
      return;
    }
    byte[] response = "hello".getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("X-Reply", "yes");
    exchange.sendResponseHeaders(200, response.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(response);
    }
  }

  private Received last() {
    return received.getLast();
  }

  private CapturedRequest request(
      String pathAndQuery, String method, String body, Map<String, String> headers) {
    return new CapturedRequest(base + pathAndQuery, method, body, "fetch", headers);
  }

  private CapturedRequest get(String pathAndQuery) {
    return request(pathAndQuery, "GET", null, Map.of());
  }

  @Nested
  class Send {

    @Test
    void shouldReplacePathSegmentByIndex() throws Exception {
      CapturedRequest request = get("/api/users/7/profile");
      InsertionPoint point = new InsertionPoint(request, Location.PATH, "2", "7");

      http.send(request, Mutation.setParam(point, "8 x/y"));

      assertThat(last().rawPath()).isEqualTo("/api/users/8%20x%2Fy/profile");
    }

    @Test
    void shouldReplaceQueryParameterUrlEncoded() throws Exception {
      CapturedRequest request = get("/search?id=3&sort=a");
      InsertionPoint point = new InsertionPoint(request, Location.QUERY, "id", "3");

      http.send(request, Mutation.setParam(point, "1' OR '1'='1"));

      assertThat(last().rawQuery()).isEqualTo("id=1%27+OR+%271%27%3D%271&sort=a");
    }

    @Test
    void shouldReplaceFormParameterUrlEncoded() throws Exception {
      CapturedRequest request =
          request(
              "/login",
              "POST",
              "user=bob&pass=secret",
              Map.of("content-type", "application/x-www-form-urlencoded"));
      InsertionPoint point = new InsertionPoint(request, Location.FORM, "user", "bob");

      http.send(request, Mutation.setParam(point, "<a&b>"));

      assertThat(last().body()).isEqualTo("user=%3Ca%26b%3E&pass=secret");
    }

    @Test
    void shouldReplaceJsonLeafWithString() throws Exception {
      CapturedRequest request =
          request(
              "/api/order",
              "POST",
              "{\"user\":{\"name\":\"bob\"},\"items\":[{\"id\":1}]}",
              Map.of("content-type", "application/json"));
      InsertionPoint point = new InsertionPoint(request, Location.JSON, "items[0].id", "1");

      http.send(request, Mutation.setParam(point, "1 OR 1=1"));

      JsonNode sent = JsonMapper.builder().build().readTree(last().body());
      assertThat(sent.get("items").get(0).get("id").isString()).isTrue();
      assertThat(sent.get("items").get(0).get("id").stringValue()).isEqualTo("1 OR 1=1");
      assertThat(sent.get("user").get("name").stringValue()).isEqualTo("bob");
    }

    @Test
    void shouldReplaceHeader() throws Exception {
      CapturedRequest request = request("/", "GET", null, Map.of("x-token", "abc"));
      InsertionPoint point = new InsertionPoint(request, Location.HEADER, "x-token", "abc");

      http.send(request, Mutation.setParam(point, "evil"));

      assertThat(last().headers().getFirst("X-Token")).isEqualTo("evil");
    }

    @Test
    void shouldReplaceCookiePair() throws Exception {
      CapturedRequest request =
          request("/", "GET", null, Map.of("cookie", "theme=dark; session=xyz"));
      InsertionPoint point = new InsertionPoint(request, Location.COOKIE, "session", "xyz");

      http.send(request, Mutation.setParam(point, "evil"));

      assertThat(last().headers().getFirst("Cookie")).isEqualTo("theme=dark; session=evil");
    }

    @Test
    void shouldAddHeader() throws Exception {
      http.send(get("/"), Mutation.addHeader("X-Forwarded-For", "10.0.0.1"));

      assertThat(last().headers().getFirst("X-Forwarded-For")).isEqualTo("10.0.0.1");
    }

    @Test
    void shouldOverrideMethod() throws Exception {
      http.send(get("/"), Mutation.method("OPTIONS"));

      assertThat(last().method()).isEqualTo("OPTIONS");
    }

    @Test
    void shouldSendRequestUnchangedWithoutMutation() throws Exception {
      CapturedRequest request =
          request(
              "/items?page=2",
              "PUT",
              "{\"a\":1}",
              Map.of("content-type", "application/json", "x-token", "abc"));

      http.send(request, Mutation.none());

      assertThat(last().method()).isEqualTo("PUT");
      assertThat(last().rawPath()).isEqualTo("/items");
      assertThat(last().rawQuery()).isEqualTo("page=2");
      assertThat(last().body()).isEqualTo("{\"a\":1}");
      assertThat(last().headers().getFirst("X-Token")).isEqualTo("abc");
    }

    @Test
    void shouldLeaveOriginalRequestUnchanged() throws Exception {
      Map<String, String> headers =
          Map.of("content-type", "application/json", "cookie", "session=xyz", "x-token", "abc");
      String body = "{\"user\":{\"name\":\"bob\"}}";
      CapturedRequest request = request("/api/users/7?id=3", "POST", body, headers);
      List<Mutation> mutations =
          List.of(
              Mutation.setParam(new InsertionPoint(request, Location.PATH, "2", "7"), "8"),
              Mutation.setParam(new InsertionPoint(request, Location.QUERY, "id", "3"), "4"),
              Mutation.setParam(
                  new InsertionPoint(request, Location.JSON, "user.name", "bob"), "x"),
              Mutation.setParam(
                  new InsertionPoint(request, Location.HEADER, "x-token", "abc"), "y"),
              Mutation.setParam(
                  new InsertionPoint(request, Location.COOKIE, "session", "xyz"), "z"),
              Mutation.addHeader("X-Extra", "1"),
              Mutation.method("DELETE"));

      for (Mutation mutation : mutations) {
        http.send(request, mutation);
      }

      assertThat(request)
          .isEqualTo(
              new CapturedRequest(base + "/api/users/7?id=3", "POST", body, "fetch", headers));
    }

    @Test
    void shouldSkipHeadersThatHttpClientRefuses() throws Exception {
      CapturedRequest request =
          request(
              "/",
              "GET",
              null,
              Map.of(
                  "host", "other.test",
                  "content-length", "99",
                  "connection", "keep-alive",
                  ":authority", "other.test",
                  "accept-encoding", "gzip",
                  "x-kept", "1"));

      Exchange exchange = http.send(request, Mutation.none());

      assertThat(exchange.request().headers()).containsOnlyKeys("x-kept");
      assertThat(last().headers().getFirst("Host")).isNotEqualTo("other.test");
    }

    @Test
    void shouldSkipConditionalHeaders() throws Exception {
      CapturedRequest request =
          request(
              "/",
              "GET",
              null,
              Map.of(
                  "if-none-match", "W/\"1\"",
                  "if-modified-since", "Tue, 15 Dec 2026 10:00:00 GMT",
                  "x-kept", "1"));

      Exchange exchange = http.send(request, Mutation.none());

      assertThat(exchange.request().headers()).containsOnlyKeys("x-kept");
    }

    @Test
    void shouldReturnSentRequestResponseAndTime() throws Exception {
      CapturedRequest request = get("/a?b=1#frag");
      InsertionPoint point = new InsertionPoint(request, Location.QUERY, "b", "1");

      Exchange exchange = http.send(request, Mutation.setParam(point, "2"));

      assertThat(exchange.request().method()).isEqualTo("GET");
      assertThat(exchange.request().uri()).hasToString(base + "/a?b=2");
      assertThat(exchange.response().status()).isEqualTo(200);
      assertThat(exchange.response().body()).isEqualTo("hello");
      assertThat(exchange.response().headers()).containsEntry("x-reply", List.of("yes"));
      assertThat(exchange.elapsed()).isPositive();
    }
  }

  @Nested
  class Budget {

    @Test
    void shouldRefuseOnceLimitIsReached() throws Exception {
      try (Http limited = new Http(2)) {
        CapturedRequest request = get("/");
        limited.send(request, Mutation.none());
        limited.send(request, Mutation.none());

        assertThatThrownBy(() -> limited.send(request, Mutation.none()))
            .isInstanceOf(RequestBudgetExceededException.class);
        assertThat(received).hasSize(2);
      }
    }

    @Test
    void shouldRefuseEveryRequestWithZeroLimit() {
      try (Http limited = new Http(0)) {
        assertThatThrownBy(() -> limited.send(get("/"), Mutation.none()))
            .isInstanceOf(RequestBudgetExceededException.class);
        assertThat(received).isEmpty();
      }
    }

    @Test
    void shouldRejectNegativeLimit() {
      assertThatThrownBy(() -> new Http(-1)).isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  class Redirects {

    @Test
    void shouldNotFollowByDefault() throws Exception {
      Exchange exchange = http.send(get("/redirect"), Mutation.none());

      assertThat(exchange.response().status()).isEqualTo(302);
      assertThat(exchange.response().headers()).containsEntry("location", List.of("/target"));
      assertThat(received).hasSize(1);
    }

    @Test
    void shouldFollowWhenAsked() throws Exception {
      Exchange exchange = http.send(get("/redirect"), Mutation.none().followingRedirects());

      assertThat(exchange.response().status()).isEqualTo(200);
      assertThat(last().rawPath()).isEqualTo("/target");
      assertThat(exchange.elapsed()).isGreaterThan(Duration.ZERO);
    }
  }
}
