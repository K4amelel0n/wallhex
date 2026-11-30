package wallhex.crawler.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import wallhex.crawler.browser.PlaywrightBrowser;

class StateFingerprintObservationTest {

  private static HttpServer server;
  private static volatile String servedHtml = "";
  private static String pageUrl;

  @BeforeAll
  static void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          byte[] body = servedHtml.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "text/html; charset=UTF-8");
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    server.start();
    pageUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/page";
  }

  @AfterAll
  static void stopServer() {
    server.stop(0);
  }

  private static StateFingerprint fingerprintOf(PlaywrightBrowser browser, String html) {
    servedHtml = html;
    browser.navigate(pageUrl);
    var observation = browser.observe();
    return new StateFingerprint(observation.url(), observation.interactionCandidates());
  }

  @Nested
  class ChangeOnTheSamePage {

    @ParameterizedTest(name = "{0}")
    @MethodSource("changesThatKeepTheState")
    void shouldKeepFingerprint(String name, String before, String after) {
      try (var browser = new PlaywrightBrowser()) {
        var first = fingerprintOf(browser, before);
        var second = fingerprintOf(browser, after);

        assertFalse(first.selectors().isEmpty());
        assertEquals(first, second);
      }
    }

    static Stream<Arguments> changesThatKeepTheState() {
      return Stream.of(
          Arguments.of(
              "button text changes",
              "<button>Cart (3)</button><a href=\"/shop\">Shop</a>",
              "<button>Cart (4)</button><a href=\"/shop\">Shop</a>"),
          Arguments.of(
              "link text changes",
              "<a href=\"/shop\">Sale 10%</a>",
              "<a href=\"/shop\">Sale 20%</a>"),
          Arguments.of(
              "banner added above the button",
              "<div><button>Save</button></div>",
              "<p>Banner</p><div><button>Save</button></div>"),
          Arguments.of(
              "unstable id changes",
              "<button id=\"cart-3\">Cart</button>",
              "<button id=\"cart-4\">Cart</button>"));
    }
  }
}
