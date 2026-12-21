package wallhex.engine.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.auth.Session;
import wallhex.auth.SessionCookie;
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

class IdorTest {

  private static final String URL = "http://app.test/api/orders/1";
  private static final String ORDER = "{\"id\":1,\"owner\":\"alice\"}";
  private static final Session BOB =
      new Session("{}", List.of(new SessionCookie("sid", "b", "app.test", "/")), Optional.empty());
  private static final Mutation AS_BOB = Mutation.withSession(BOB);
  private static final Mutation AS_ANONYMOUS = Mutation.withSession(Session.anonymous());

  private final Http http = mock(Http.class);
  private final FindingCollector collector = new FindingCollector();
  private final Idor rule = new Idor(BOB);

  IdorTest() {
    new RuleRegistry(List.of(rule), http, collector);
  }

  private static Exchange exchange(String url, int status, String body) {
    return new Exchange(
        new Exchange.Request("GET", URI.create(url), Map.of(), null),
        new Exchange.Response(status, Map.of(), body),
        Duration.ofMillis(5));
  }

  private static Sample sample(String method, String url, int status) {
    return new Sample(
        new CapturedRequest(url, method, null, "fetch", Map.of("cookie", "sid=a")),
        exchange(url, status, ORDER));
  }

  private void respond(Mutation mutation, int status, String body) throws Exception {
    when(http.send(any(), eq(mutation))).thenReturn(exchange(URL, status, body));
  }

  @Nested
  class Comparison {

    @Test
    void shouldReportSameResponseForOtherAccount() throws Exception {
      Sample sample = sample("GET", URL, 200);
      respond(AS_BOB, 200, ORDER);
      respond(AS_ANONYMOUS, 401, "");

      rule.sameObjectForOtherAccount(sample);

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding -> {
                assertThat(finding.type()).isEqualTo(VulnType.IDOR);
                assertThat(finding.location())
                    .isEqualTo(new FindingLocation.Endpoint(EndpointKey.of(sample.request())));
                assertThat(finding.evidence()).contains("status 200", "status 401");
              });
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"403, ''", "404, ''", "200, '{\"id\":3}'"})
    void shouldIgnoreDifferentResponseForOtherAccount(int status, String body) throws Exception {
      respond(AS_BOB, status, body);

      rule.sameObjectForOtherAccount(sample("GET", URL, 200));

      assertThat(collector.findings()).isEmpty();
      verify(http, never()).send(any(), eq(AS_ANONYMOUS));
    }

    @Test
    void shouldIgnorePublicEndpoint() throws Exception {
      respond(AS_BOB, 200, ORDER);
      respond(AS_ANONYMOUS, 200, ORDER);

      rule.sameObjectForOtherAccount(sample("GET", URL, 200));

      assertThat(collector.findings()).isEmpty();
    }
  }

  @Nested
  class Candidates {

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "http://app.test/api/orders/1",
          "http://app.test/api/orders/123e4567-e89b-12d3-a456-426614174000",
          "http://app.test/orders?id=1",
          "http://app.test/orders?orderId=1"
        })
    void shouldTestRequestWithObjectId(String url) throws Exception {
      respond(AS_BOB, 403, "");

      rule.sameObjectForOtherAccount(sample("GET", url, 200));

      verify(http).send(any(), eq(AS_BOB));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "http://app.test/api/orders",
          "http://app.test/api/orders/NaN",
          "http://app.test/orders?page=2",
          "http://app.test/orders?id=latest"
        })
    void shouldSkipRequestWithoutObjectId(String url) throws Exception {
      rule.sameObjectForOtherAccount(sample("GET", url, 200));

      verifyNoInteractions(http);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"POST", "PUT", "PATCH"})
    void shouldSkipMethodThatMayChangeData(String method) throws Exception {
      rule.sameObjectForOtherAccount(sample(method, URL, 200));

      verifyNoInteractions(http);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = {302, 401, 404, 500})
    void shouldSkipUnsuccessfulBaseline(int status) throws Exception {
      rule.sameObjectForOtherAccount(sample("GET", URL, status));

      verifyNoInteractions(http);
    }
  }
}
