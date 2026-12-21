package wallhex.engine.rules.cookies;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static wallhex.engine.rules.cookies.CookieSamples.withSetCookie;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.engine.finding.FindingCollector;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Http;
import wallhex.engine.rule.RuleRegistry;

public class CookieWithoutSecureTest {

  private final FindingCollector collector = new FindingCollector();
  private final CookieWithoutSecure rule = new CookieWithoutSecure();

  CookieWithoutSecureTest() {
    new RuleRegistry(List.of(rule), mock(Http.class), collector);
  }

  @Nested
  class Check {

    @Test
    void shouldReportCookieWithoutSecureOverHttps() {
      rule.check(withSetCookie("https://app.test/", "PHPSESSID=abc; HttpOnly"));

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding -> {
                assertThat(finding.type()).isEqualTo(VulnType.COOKIE_WITHOUT_SECURE);
                assertThat(finding.location())
                    .isEqualTo(new FindingLocation.Cookie("app.test", "PHPSESSID"));
                assertThat(finding.evidence()).isEqualTo("Set-Cookie: PHPSESSID=abc; HttpOnly");
              });
    }

    @Test
    void shouldIgnorePlainHttp() {
      rule.check(withSetCookie("http://app.test/", "PHPSESSID=abc"));

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldAcceptSecureInAnyCase() {
      rule.check(withSetCookie("https://app.test/", "id=1; SECURE"));

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldIgnoreExpiredCookie() {
      rule.check(withSetCookie("https://app.test/", "id=; expires=Thu, 01 Jan 1970 00:00:00 GMT"));

      assertThat(collector.findings()).isEmpty();
    }
  }
}
