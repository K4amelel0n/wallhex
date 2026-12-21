package wallhex.engine.rules.cookies;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static wallhex.engine.rules.cookies.CookieSamples.withSetCookie;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.engine.finding.Finding;
import wallhex.engine.finding.FindingCollector;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Http;
import wallhex.engine.rule.RuleRegistry;

public class CookieWithoutSameSiteTest {

  private final FindingCollector collector = new FindingCollector();
  private final CookieWithoutSameSite rule = new CookieWithoutSameSite();

  CookieWithoutSameSiteTest() {
    new RuleRegistry(List.of(rule), mock(Http.class), collector);
  }

  @Nested
  class Check {

    @ParameterizedTest(name = "{0}")
    @CsvSource(
        delimiter = '|',
        value = {
          "id=1; HttpOnly | SameSite missing in Set-Cookie: id=1; HttpOnly",
          "id=1; SameSite=None; Secure | SameSite=None in Set-Cookie: id=1; SameSite=None; Secure",
          "id=1; SameSite=Loose | SameSite=Loose is not Strict, Lax or None in Set-Cookie: id=1;"
              + " SameSite=Loose"
        })
    void shouldReportUnsafeSameSite(String setCookie, String evidence) {
      rule.check(withSetCookie("http://app.test/", setCookie));

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding -> {
                assertThat(finding.type()).isEqualTo(VulnType.COOKIE_WITHOUT_SAMESITE);
                assertThat(finding.location())
                    .isEqualTo(new FindingLocation.Cookie("app.test", "id"));
                assertThat(finding.evidence()).isEqualTo(evidence);
              });
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"id=1; SameSite=Strict", "id=1; SameSite=Lax", "id=1; samesite=lax"})
    void shouldAcceptStrictOrLax(String setCookie) {
      rule.check(withSetCookie("http://app.test/", setCookie));

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldIgnoreExpiredCookie() {
      rule.check(withSetCookie("http://app.test/", "id=; Max-Age=0"));

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldReportEachCookieSeparately() {
      rule.check(withSetCookie("http://app.test/", "a=1", "b=2; SameSite=Strict", "c=3"));

      assertThat(collector.findings())
          .extracting(Finding::location)
          .containsExactlyInAnyOrder(
              new FindingLocation.Cookie("app.test", "a"),
              new FindingLocation.Cookie("app.test", "c"));
    }
  }
}
