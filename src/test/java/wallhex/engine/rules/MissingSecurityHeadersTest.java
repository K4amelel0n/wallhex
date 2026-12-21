package wallhex.engine.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.finding.Finding;
import wallhex.engine.finding.FindingCollector;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Http;
import wallhex.engine.model.EndpointKey;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.RuleRegistry;

public class MissingSecurityHeadersTest {

  private static final Map<String, List<String>> ALL_HEADERS =
      Map.of(
          "content-type", List.of("text/html; charset=utf-8"),
          "content-security-policy", List.of("default-src 'self'"),
          "x-content-type-options", List.of("nosniff"),
          "x-frame-options", List.of("DENY"),
          "referrer-policy", List.of("no-referrer"));

  private final FindingCollector collector = new FindingCollector();
  private final MissingSecurityHeaders rule = new MissingSecurityHeaders();

  MissingSecurityHeadersTest() {
    new RuleRegistry(List.of(rule), mock(Http.class), collector);
  }

  private static Sample sample(String url, int status, Map<String, List<String>> headers) {
    Exchange exchange =
        new Exchange(
            new Exchange.Request("GET", URI.create(url), Map.of(), null),
            new Exchange.Response(status, headers, "<html></html>"),
            Duration.ofMillis(5));
    return new Sample(new CapturedRequest(url, "GET", null, "document"), exchange);
  }

  private static Map<String, List<String>> without(String... names) {
    Map<String, List<String>> headers = new HashMap<>(ALL_HEADERS);
    for (String name : names) {
      headers.remove(name);
    }
    return headers;
  }

  @Nested
  class Check {

    @Test
    void shouldReportNothingWhenAllHeadersPresent() {
      rule.check(sample("http://app.test/", 200, ALL_HEADERS));

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldReportMissingCsp() {
      rule.check(sample("http://app.test/", 200, without("content-security-policy")));

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding -> {
                assertThat(finding.type()).isEqualTo(VulnType.MISSING_SECURITY_HEADERS);
                assertThat(finding.evidence()).isEqualTo("Missing: Content-Security-Policy");
              });
    }

    @Test
    void shouldListAllMissingHeadersInOneFinding() {
      rule.check(sample("http://app.test/", 200, Map.of("content-type", List.of("text/html"))));

      assertThat(collector.findings())
          .singleElement()
          .extracting(Finding::evidence)
          .isEqualTo(
              "Missing: Content-Security-Policy, X-Content-Type-Options, X-Frame-Options, Referrer-Policy");
    }

    @Test
    void shouldRejectNosniffReplacedByOtherValue() {
      Map<String, List<String>> headers = new HashMap<>(ALL_HEADERS);
      headers.put("x-content-type-options", List.of("sniff"));

      rule.check(sample("http://app.test/", 200, headers));

      assertThat(collector.findings())
          .singleElement()
          .extracting(Finding::evidence)
          .isEqualTo("Missing: X-Content-Type-Options");
    }

    @Test
    void shouldAcceptFrameAncestorsInsteadOfXFrameOptions() {
      Map<String, List<String>> headers = without("x-frame-options");
      headers.put("content-security-policy", List.of("frame-ancestors 'none'"));

      rule.check(sample("http://app.test/", 200, headers));

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldReportMissingReferrerPolicy() {
      rule.check(sample("http://app.test/", 200, without("referrer-policy")));

      assertThat(collector.findings())
          .singleElement()
          .extracting(Finding::evidence)
          .isEqualTo("Missing: Referrer-Policy");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
        delimiter = '|',
        value = {
          "unsafe-url | Missing: Referrer-Policy=unsafe-url",
          "No-Referrer-When-Downgrade | Missing: Referrer-Policy=no-referrer-when-downgrade",
          "no-referrer, unsafe-url | Missing: Referrer-Policy=unsafe-url",
          "unsafe-url, future-policy | Missing: Referrer-Policy=unsafe-url",
          "future-policy | Missing: Referrer-Policy"
        })
    void shouldReportWeakReferrerPolicy(String value, String evidence) {
      Map<String, List<String>> headers = new HashMap<>(ALL_HEADERS);
      headers.put("referrer-policy", List.of(value));

      rule.check(sample("http://app.test/", 200, headers));

      assertThat(collector.findings())
          .singleElement()
          .extracting(Finding::evidence)
          .isEqualTo(evidence);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
        delimiter = '|',
        value = {
          "strict-origin-when-cross-origin",
          "same-origin",
          "unsafe-url, strict-origin-when-cross-origin",
          "strict-origin, future-policy"
        })
    void shouldAcceptSafeReferrerPolicy(String value) {
      Map<String, List<String>> headers = new HashMap<>(ALL_HEADERS);
      headers.put("referrer-policy", List.of(value));

      rule.check(sample("http://app.test/", 200, headers));

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldIgnoreNonHtmlResponse() {
      Map<String, List<String>> headers = Map.of("content-type", List.of("application/json"));

      rule.check(sample("http://app.test/api", 200, headers));

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldIgnoreRedirect() {
      rule.check(sample("http://app.test/", 302, Map.of("content-type", List.of("text/html"))));

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldReportOncePerEndpoint() {
      Map<String, List<String>> headers = Map.of("content-type", List.of("text/html"));

      rule.check(sample("http://app.test/a", 200, headers));
      rule.check(sample("http://app.test/b", 200, headers));

      assertThat(collector.findings())
          .extracting(Finding::location)
          .containsExactlyInAnyOrder(
              new FindingLocation.Endpoint(new EndpointKey("GET", "/a")),
              new FindingLocation.Endpoint(new EndpointKey("GET", "/b")));
    }

    @Test
    void shouldMergeRepeatedRequestsToSameEndpoint() {
      Map<String, List<String>> headers = Map.of("content-type", List.of("text/html"));

      rule.check(sample("http://app.test/a", 200, headers));
      rule.check(sample("http://app.test/a", 200, headers));

      assertThat(collector.findings())
          .extracting(Finding::location)
          .containsExactly(new FindingLocation.Endpoint(new EndpointKey("GET", "/a")));
    }
  }
}
