package wallhex.engine.rules.cookies;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.engine.http.Exchange;

public class SetCookieTest {

  private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");

  private static SetCookie parse(String header) {
    return SetCookie.parse(header).orElseThrow();
  }

  @Nested
  class Parse {

    @Test
    void shouldReadNameAndAttributes() {
      SetCookie cookie = parse("PHPSESSID=abc123; path=/; HttpOnly; SameSite=Lax");

      assertThat(cookie.name()).isEqualTo("PHPSESSID");
      assertThat(cookie.has("httponly")).isTrue();
      assertThat(cookie.attribute("samesite")).contains("Lax");
      assertThat(cookie.attribute("path")).contains("/");
    }

    @Test
    void shouldMatchAttributeNamesIgnoringCase() {
      SetCookie cookie = parse("id=1; SECURE; httpOnly");

      assertThat(cookie.has("Secure")).isTrue();
      assertThat(cookie.has("HttpOnly")).isTrue();
    }

    @Test
    void shouldReportAbsentAttribute() {
      SetCookie cookie = parse("id=1; path=/");

      assertThat(cookie.has("secure")).isFalse();
      assertThat(cookie.attribute("samesite")).isEmpty();
    }

    @Test
    void shouldKeepEmptyValue() {
      assertThat(parse("id=; path=/").name()).isEqualTo("id");
    }

    @Test
    void shouldKeepWholeHeader() {
      assertThat(parse(" id=1; Secure ").header()).isEqualTo("id=1; Secure");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"noequals", "=value", " =value; Secure"})
    void shouldRejectHeaderWithoutName(String header) {
      assertThat(SetCookie.parse(header)).isEmpty();
    }
  }

  @Nested
  class IsExpired {

    @Test
    void shouldTreatZeroMaxAgeAsExpired() {
      assertThat(parse("id=; Max-Age=0").isExpired(NOW)).isTrue();
    }

    @Test
    void shouldTreatPositiveMaxAgeAsLive() {
      assertThat(parse("id=1; Max-Age=3600").isExpired(NOW)).isFalse();
    }

    @Test
    void shouldTreatPastExpiresAsExpired() {
      assertThat(parse("id=; expires=Thu, 01 Jan 1970 00:00:00 GMT").isExpired(NOW)).isTrue();
    }

    @Test
    void shouldAcceptDashedExpiresDate() {
      assertThat(parse("id=; expires=Thu, 01-Jan-1970 00:00:00 GMT").isExpired(NOW)).isTrue();
    }

    @Test
    void shouldTreatFutureExpiresAsLive() {
      assertThat(parse("id=1; expires=Fri, 01 Jan 2100 00:00:00 GMT").isExpired(NOW)).isFalse();
    }

    @Test
    void shouldPreferMaxAgeOverExpires() {
      SetCookie cookie = parse("id=1; expires=Thu, 01 Jan 1970 00:00:00 GMT; Max-Age=3600");

      assertThat(cookie.isExpired(NOW)).isFalse();
    }

    @Test
    void shouldTreatSessionCookieAsLive() {
      assertThat(parse("id=1").isExpired(NOW)).isFalse();
    }

    @Test
    void shouldTreatUnreadableExpiresAsLive() {
      assertThat(parse("id=1; expires=tomorrow").isExpired(NOW)).isFalse();
    }
  }

  @Nested
  class Live {

    @Test
    void shouldReturnEveryParsedLiveCookie() {
      Exchange.Response response =
          new Exchange.Response(
              200,
              Map.of("set-cookie", List.of("a=1; HttpOnly", "b=2", "gone=; Max-Age=0", "noequals")),
              "");

      assertThat(SetCookie.live(response)).extracting(SetCookie::name).containsExactly("a", "b");
    }

    @Test
    void shouldReturnNothingWithoutSetCookie() {
      assertThat(SetCookie.live(new Exchange.Response(200, Map.of(), ""))).isEmpty();
    }
  }
}
