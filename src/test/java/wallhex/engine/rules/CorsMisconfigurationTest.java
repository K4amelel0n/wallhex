package wallhex.engine.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import wallhex.engine.finding.FindingCollector;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Http;
import wallhex.engine.http.Mutation;
import wallhex.engine.model.EndpointKey;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.RuleRegistry;

class CorsMisconfigurationTest {

  private static final String URL = "http://app.test/api/account";
  private static final String EVIL = "https://evil.example";
  private static final String NULL = "null";
  private static final Mutation FROM_EVIL = Mutation.addHeader("Origin", EVIL);
  private static final Mutation FROM_NULL = Mutation.addHeader("Origin", NULL);

  private final Http http = mock(Http.class);
  private final FindingCollector collector = new FindingCollector();
  private final CorsMisconfiguration rule = new CorsMisconfiguration();
  private final Sample sample =
      new Sample(
          new CapturedRequest(URL, "GET", null, "fetch", Map.of("cookie", "sid=a")),
          exchange("", ""));

  CorsMisconfigurationTest() {
    new RuleRegistry(List.of(rule), http, collector);
  }

  private static Exchange exchange(String allowOrigin, String allowCredentials) {
    Map<String, List<String>> headers = new HashMap<>();
    if (!allowOrigin.isEmpty()) {
      headers.put("access-control-allow-origin", List.of(allowOrigin));
    }
    if (!allowCredentials.isEmpty()) {
      headers.put("access-control-allow-credentials", List.of(allowCredentials));
    }
    return new Exchange(
        new Exchange.Request("GET", URI.create(URL), Map.of(), null),
        new Exchange.Response(200, headers, "{}"),
        Duration.ofMillis(5));
  }

  private void respond(Mutation mutation, String allowOrigin, String allowCredentials)
      throws Exception {
    when(http.send(any(), eq(mutation))).thenReturn(exchange(allowOrigin, allowCredentials));
  }

  @Nested
  class Verdict {

    @ParameterizedTest(name = "{0}")
    @CsvSource({
      "reflected with credentials, https://evil.example, true, null, '', CORS_MISCONFIGURATION_WITH_CREDENTIALS",
      "reflected without credentials, https://evil.example, '', null, '', CORS_MISCONFIGURATION",
      "wildcard, *, '', *, '', CORS_MISCONFIGURATION",
      "wildcard with credentials, *, true, *, true, CORS_MISCONFIGURATION",
      "only null allowed with credentials, '', '', null, true, CORS_MISCONFIGURATION_WITH_CREDENTIALS",
      "credentials not exactly true, https://evil.example, TRUE, '', '', CORS_MISCONFIGURATION",
      "evil wildcard and null reflected with credentials, *, '', null, true, CORS_MISCONFIGURATION_WITH_CREDENTIALS"
    })
    void shouldReportWorstProbe(
        String name,
        String evilOrigin,
        String evilCredentials,
        String nullOrigin,
        String nullCredentials,
        VulnType expected)
        throws Exception {
      respond(FROM_EVIL, evilOrigin, evilCredentials);
      respond(FROM_NULL, nullOrigin, nullCredentials);

      rule.untrustedOrigin(sample);

      assertThat(collector.findings())
          .singleElement()
          .satisfies(finding -> assertThat(finding.type()).isEqualTo(expected));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
      "no CORS headers, '', '', '', ''",
      "fixed trusted origin, https://shop.example, true, https://shop.example, true"
    })
    void shouldIgnoreOriginThatIsNotAllowed(
        String name,
        String evilOrigin,
        String evilCredentials,
        String nullOrigin,
        String nullCredentials)
        throws Exception {
      respond(FROM_EVIL, evilOrigin, evilCredentials);
      respond(FROM_NULL, nullOrigin, nullCredentials);

      rule.untrustedOrigin(sample);

      assertThat(collector.findings()).isEmpty();
    }
  }

  @Nested
  class Report {

    @Test
    void shouldReportEndpointWithBothProbesInEvidence() throws Exception {
      respond(FROM_EVIL, EVIL, "true");
      respond(FROM_NULL, "", "");

      rule.untrustedOrigin(sample);

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding -> {
                assertThat(finding.location())
                    .isEqualTo(new FindingLocation.Endpoint(EndpointKey.of(sample.request())));
                assertThat(finding.evidence())
                    .isEqualTo(
                        "Origin: https://evil.example -> ACAO: https://evil.example, ACAC: true;"
                            + " Origin: null -> no ACAO");
              });
    }

    @Test
    void shouldUseExchangeOfWorstProbe() throws Exception {
      respond(FROM_EVIL, "*", "");
      respond(FROM_NULL, NULL, "true");

      rule.untrustedOrigin(sample);

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding ->
                  assertThat(
                          finding
                              .exchange()
                              .response()
                              .headers()
                              .get("access-control-allow-origin"))
                      .containsExactly(NULL));
    }
  }

  @Nested
  class Probes {

    @Test
    void shouldSendUntrustedAndNullOrigin() throws Exception {
      respond(FROM_EVIL, "", "");
      respond(FROM_NULL, "", "");

      rule.untrustedOrigin(sample);

      verify(http).send(sample.request(), FROM_EVIL);
      verify(http).send(sample.request(), FROM_NULL);
    }
  }
}
