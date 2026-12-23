package wallhex.engine.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.finding.FindingCollector;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Http;
import wallhex.engine.http.Mutation;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Location;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.RuleRegistry;

public class OpenRedirectTest {

  private static final String ALLOWED = "https://github.com/shop";
  private static final String URL = "http://app.test/redirect?to=" + ALLOWED;

  private final Http http = mock(Http.class);
  private final FindingCollector collector = new FindingCollector();
  private final OpenRedirect rule = new OpenRedirect();

  OpenRedirectTest() {
    new RuleRegistry(List.of(rule), http, collector);
  }

  private static InsertionPoint queryPoint() {
    return new InsertionPoint(
        new CapturedRequest(URL, "GET", null, "document"), Location.QUERY, "to", ALLOWED);
  }

  private static Sample sample(InsertionPoint point) {
    return new Sample(point.request(), exchange(302, ALLOWED));
  }

  private static Exchange exchange(int status, String location) {
    Map<String, List<String>> headers =
        location == null ? Map.of() : Map.of("location", List.of(location));
    return new Exchange(
        new Exchange.Request("GET", URI.create(URL), Map.of(), null),
        new Exchange.Response(status, headers, ""),
        Duration.ofMillis(5));
  }

  private void respondWith(int status, UnaryOperator<String> locationForValue) throws Exception {
    when(http.send(any(), any()))
        .thenAnswer(
            invocation -> {
              Mutation mutation = invocation.getArgument(1);
              return exchange(status, locationForValue.apply(mutation.value()));
            });
  }

  @Nested
  class Payload {

    @Test
    void shouldSendPayloadsInOrderWhenNoneRedirects() throws Exception {
      InsertionPoint point = queryPoint();
      respondWith(400, value -> null);

      rule.redirected(sample(point), point);

      ArgumentCaptor<Mutation> mutation = ArgumentCaptor.forClass(Mutation.class);
      verify(http, times(3)).send(any(), mutation.capture());
      assertThat(mutation.getAllValues())
          .extracting(Mutation::value)
          .containsExactly(
              "https://evil.example", "//evil.example", "https://evil.example/?" + ALLOWED);
    }

    @Test
    void shouldNotFollowRedirects() throws Exception {
      InsertionPoint point = queryPoint();
      respondWith(400, value -> null);

      rule.redirected(sample(point), point);

      ArgumentCaptor<Mutation> mutation = ArgumentCaptor.forClass(Mutation.class);
      verify(http, times(3)).send(any(), mutation.capture());
      assertThat(mutation.getAllValues()).noneMatch(Mutation::followRedirects);
    }

    @Test
    void shouldStopAfterFirstRedirectToUntrustedHost() throws Exception {
      InsertionPoint point = queryPoint();
      respondWith(302, value -> value);

      rule.redirected(sample(point), point);

      verify(http, times(1)).send(any(), any());
      assertThat(collector.findings()).hasSize(1);
    }
  }

  @Nested
  class Redirected {

    static Stream<Arguments> vulnerableRedirects() {
      return Stream.of(
          Arguments.of("raw value", 302, (UnaryOperator<String>) v -> v),
          Arguments.of(
              "protocol-relative only",
              301,
              (UnaryOperator<String>) v -> v.startsWith("//") ? v : null),
          Arguments.of(
              "substring allow list",
              302,
              (UnaryOperator<String>) v -> v.contains(ALLOWED) ? v : null),
          Arguments.of("see other", 303, (UnaryOperator<String>) v -> v),
          Arguments.of("temporary redirect", 307, (UnaryOperator<String>) v -> v));
    }

    static Stream<Arguments> safeResponses() {
      return Stream.of(
          Arguments.of("fixed redirect", 302, (UnaryOperator<String>) v -> ALLOWED),
          Arguments.of("same-host relative redirect", 302, (UnaryOperator<String>) v -> "/home"),
          Arguments.of("untrusted host in path", 302, (UnaryOperator<String>) v -> "/evil.example"),
          Arguments.of("not a redirect", 200, (UnaryOperator<String>) v -> v),
          Arguments.of("redirect without location", 302, (UnaryOperator<String>) v -> null),
          Arguments.of("invalid location", 302, (UnaryOperator<String>) v -> "http://bad host/"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("vulnerableRedirects")
    void shouldReportRedirectToUntrustedHost(
        String name, int status, UnaryOperator<String> location) throws Exception {
      InsertionPoint point = queryPoint();
      respondWith(status, location);

      rule.redirected(sample(point), point);

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding -> {
                assertThat(finding.type()).isEqualTo(VulnType.OPEN_REDIRECT);
                assertThat(finding.location())
                    .isEqualTo(new FindingLocation.Parameter(point.key()));
                assertThat(finding.confidence()).isEqualTo(1.0);
              });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("safeResponses")
    void shouldIgnoreResponse(String name, int status, UnaryOperator<String> location)
        throws Exception {
      InsertionPoint point = queryPoint();
      respondWith(status, location);

      rule.redirected(sample(point), point);

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldPutPayloadStatusAndLocationInEvidence() throws Exception {
      InsertionPoint point = queryPoint();
      respondWith(302, value -> value.startsWith("//") ? value : null);

      rule.redirected(sample(point), point);

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding ->
                  assertThat(finding.evidence())
                      .isEqualTo(
                          "Redirect with payload //evil.example: 302 Location: //evil.example"));
    }
  }
}
