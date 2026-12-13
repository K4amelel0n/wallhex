package wallhex.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class AuthenticatorTest {

  private static final String LOGIN_PAGE =
      """
      <form method="post" action="/login">
        <input type="text" name="user" id="user">
        <input type="password" name="pass" id="pass">
        <button type="submit" id="submit">Log in</button>
      </form>
      """;

  private static final String LOGIN_PAGE_WITH_BANNER =
      """
      <div class="cc-window" style="position: fixed; inset: 0; background: white; z-index: 10">
        <button class="cc-dismiss"
                onclick="document.querySelector('.cc-window').remove()">Got it</button>
      </div>
      """
          + LOGIN_PAGE;

  private static final String LOGIN_PAGE_WITH_LATE_DIALOG =
      """
      <script>
        fetch('/api/config').then(() => {
          const backdrop = document.createElement('div');
          backdrop.id = 'backdrop';
          backdrop.style = 'position: fixed; inset: 0; background: black; z-index: 10';
          document.body.appendChild(backdrop);
          document.addEventListener('keydown', event => {
            if (event.key === 'Escape') backdrop.remove();
          });
        });
      </script>
      """
          + LOGIN_PAGE;

  private static final String HOME_PAGE =
      """
      <script>fetch('/api/me', {headers: {Authorization: 'Bearer t0ken'}});</script>
      <a id="logout" href="/logout">Logout</a>
      <nav style="display: none"><a id="complain" href="/complain">Complain</a></nav>
      """;

  private static final String FAILED_PAGE = "<p>Invalid username or password</p>";

  private static final Account ALICE = new Account("alice", "alice", "secret");
  private static final Duration TIMEOUT = Duration.ofSeconds(2);

  private HttpServer server;

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          String path = exchange.getRequestURI().getPath();
          switch (path) {
            case "/login" -> login(exchange);
            case "/banner-login" -> respond(exchange, LOGIN_PAGE_WITH_BANNER);
            case "/dialog-login" -> respond(exchange, LOGIN_PAGE_WITH_LATE_DIALOG);
            case "/home" ->
                respond(exchange, isLoggedIn(exchange) ? HOME_PAGE : "<p>Please log in</p>");
            default -> respond(exchange, "{}");
          }
        });
    server.start();
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
  }

  private void login(HttpExchange exchange) throws IOException {
    if (!exchange.getRequestMethod().equals("POST")) {
      respond(exchange, LOGIN_PAGE);
      return;
    }
    String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    if (!body.equals("user=alice&pass=secret")) {
      respond(exchange, FAILED_PAGE);
      return;
    }
    exchange.getResponseHeaders().add("Set-Cookie", "sid=abc; Path=/");
    exchange.getResponseHeaders().add("Location", "/home");
    exchange.sendResponseHeaders(302, -1);
    exchange.close();
  }

  private static boolean isLoggedIn(HttpExchange exchange) {
    String cookie = exchange.getRequestHeaders().getFirst("Cookie");
    return cookie != null && cookie.contains("sid=abc");
  }

  private static void respond(HttpExchange exchange, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
    exchange.sendResponseHeaders(200, bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }

  private Authenticator authenticator(String loginPath) {
    return authenticator(loginPath, "#logout");
  }

  private Authenticator authenticator(String loginPath, String indicator) {
    String loginUrl = "http://127.0.0.1:" + server.getAddress().getPort() + loginPath;
    AuthConfig config =
        new AuthConfig(
            loginUrl, indicator, "#user", "#pass", "#submit", ALICE.id(), List.of(ALICE));
    return new Authenticator(config, List.of(".cc-window .cc-dismiss"), TIMEOUT);
  }

  @Nested
  class Login {

    @Test
    void shouldReturnSessionWithCookie() {
      Session session = authenticator("/login").login(ALICE).session();

      assertThat(session.cookies())
          .extracting(SessionCookie::name, SessionCookie::value)
          .containsExactly(tuple("sid", "abc"));
      assertThat(session.storageState()).contains("\"sid\"");
    }

    @Test
    void shouldCaptureLoginRequest() {
      LoginResult result = authenticator("/login").login(ALICE);

      assertThat(result.loginRequests())
          .filteredOn(request -> request.method().equals("POST"))
          .singleElement()
          .satisfies(
              request -> {
                assertThat(request.url()).endsWith("/login");
                assertThat(request.body()).isEqualTo("user=alice&pass=secret");
                assertThat(request.response().status()).isEqualTo(302);
              });
    }

    @Test
    void shouldNotCaptureRequestsBeforeSubmit() {
      LoginResult result = authenticator("/login").login(ALICE);

      assertThat(result.loginRequests())
          .extracting(
              request -> request.method() + " " + request.url().replaceAll("^http://[^/]+", ""))
          .doesNotContain("GET /login");
    }

    @Test
    void shouldCaptureAuthorizationHeader() {
      Session session = authenticator("/login").login(ALICE).session();

      assertThat(session.authorization()).contains("Bearer t0ken");
    }

    @Test
    void shouldAcceptIndicatorHiddenInClosedMenu() {
      Session session = authenticator("/login", "#complain").login(ALICE).session();

      assertThat(session.cookies()).extracting(SessionCookie::name).containsExactly("sid");
    }

    @Test
    void shouldFailWhenIndicatorMissing() {
      Account wrongPassword = new Account("alice", "alice", "wrong");

      assertThatThrownBy(() -> authenticator("/login").login(wrongPassword))
          .isInstanceOf(LoginFailedException.class)
          .hasMessageContaining("Login as alice failed")
          .hasMessageContaining("#logout");
    }

    @Test
    void shouldCloseDialogOpenedAfterPageRequests() {
      Session session = authenticator("/dialog-login").login(ALICE).session();

      assertThat(session.cookies()).extracting(SessionCookie::name).containsExactly("sid");
    }

    @Test
    void shouldDismissOverlayBeforeFilling() {
      Session session = authenticator("/banner-login").login(ALICE).session();

      assertThat(session.cookies()).extracting(SessionCookie::name).containsExactly("sid");
    }
  }
}
