package wallhex.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SessionTest {

  private static final String STORAGE_STATE = "{\"cookies\": [], \"origins\": []}";

  @Nested
  class Anonymous {

    @Test
    void shouldHaveNoHttpHeaders() {
      assertThat(Session.anonymous().httpHeaders()).isEmpty();
    }
  }

  @Nested
  class HttpHeaders {

    @Test
    void shouldJoinCookies() {
      Session session =
          new Session(
              STORAGE_STATE,
              List.of(
                  new SessionCookie("sid", "abc", "app.test", "/"),
                  new SessionCookie("security", "low", "app.test", "/")),
              Optional.empty());

      assertThat(session.httpHeaders()).containsExactly(entry("cookie", "sid=abc; security=low"));
    }

    @Test
    void shouldAddAuthorizationWhenPresent() {
      Session session =
          new Session(
              STORAGE_STATE,
              List.of(new SessionCookie("token", "t0ken", "app.test", "/")),
              Optional.of("Bearer t0ken"));

      assertThat(session.httpHeaders())
          .containsOnly(entry("cookie", "token=t0ken"), entry("authorization", "Bearer t0ken"));
    }

    @Test
    void shouldReturnNoHeadersWhenEmpty() {
      Session session = new Session(STORAGE_STATE, List.of(), Optional.empty());

      assertThat(session.httpHeaders()).isEmpty();
    }
  }
}
