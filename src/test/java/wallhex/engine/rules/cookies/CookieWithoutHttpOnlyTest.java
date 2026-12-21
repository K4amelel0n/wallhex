package wallhex.engine.rules.cookies;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static wallhex.engine.rules.cookies.CookieSamples.withSetCookie;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.engine.finding.Finding;
import wallhex.engine.finding.FindingCollector;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Http;
import wallhex.engine.rule.RuleRegistry;

public class CookieWithoutHttpOnlyTest {

  private final FindingCollector collector = new FindingCollector();
  private final CookieWithoutHttpOnly rule = new CookieWithoutHttpOnly();

  CookieWithoutHttpOnlyTest() {
    new RuleRegistry(List.of(rule), mock(Http.class), collector);
  }

  @Nested
  class Check {

    @Test
    void shouldReportCookieWithoutHttpOnly() {
      rule.check(withSetCookie("http://app.test/", "PHPSESSID=abc; path=/"));

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding -> {
                assertThat(finding.type()).isEqualTo(VulnType.COOKIE_WITHOUT_HTTPONLY);
                assertThat(finding.location())
                    .isEqualTo(new FindingLocation.Cookie("app.test", "PHPSESSID"));
                assertThat(finding.evidence()).isEqualTo("Set-Cookie: PHPSESSID=abc; path=/");
              });
    }

    @Test
    void shouldAcceptHttpOnlyInAnyCase() {
      rule.check(withSetCookie("http://app.test/", "id=1; httponly"));

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldReportOnlyCookiesWithoutFlag() {
      rule.check(withSetCookie("http://app.test/", "a=1; HttpOnly", "b=2", "c=3"));

      assertThat(collector.findings())
          .extracting(Finding::location)
          .containsExactlyInAnyOrder(
              new FindingLocation.Cookie("app.test", "b"),
              new FindingLocation.Cookie("app.test", "c"));
    }

    @Test
    void shouldIgnoreExpiredCookie() {
      rule.check(withSetCookie("http://app.test/logout", "PHPSESSID=; Max-Age=0"));

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldReportSameCookieOncePerHost() {
      rule.check(withSetCookie("http://app.test/a", "id=1"));
      rule.check(withSetCookie("http://app.test/b", "id=2"));
      rule.check(withSetCookie("http://other.test/", "id=3"));

      assertThat(collector.findings())
          .extracting(Finding::location)
          .containsExactlyInAnyOrder(
              new FindingLocation.Cookie("app.test", "id"),
              new FindingLocation.Cookie("other.test", "id"));
    }
  }
}
