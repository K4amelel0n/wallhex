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

public class ReflectedXssTest {

  private static final String URL = "http://app.test/search?q=Apple";

  private final Http http = mock(Http.class);
  private final FindingCollector collector = new FindingCollector();
  private final ReflectedXss rule = new ReflectedXss();

  ReflectedXssTest() {
    new RuleRegistry(List.of(rule), http, collector);
  }

  private static String escapeHtml(String value) {
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;");
  }

  private static String escapeJs(String value) {
    return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("<", "\\u003c");
  }

  private static String angleBracketsOnly(String value) {
    return value.replace("<", "&lt;").replace(">", "&gt;");
  }

  private static InsertionPoint queryPoint() {
    return new InsertionPoint(
        new CapturedRequest(URL, "GET", null, "fetch"), Location.QUERY, "q", "Apple");
  }

  private static Sample sample(InsertionPoint point) {
    return new Sample(point.request(), exchange("text/html", "<p>Results for: Apple</p>"));
  }

  private static Exchange exchange(String contentType, String body) {
    return new Exchange(
        new Exchange.Request("GET", URI.create(URL), Map.of(), null),
        new Exchange.Response(200, Map.of("content-type", List.of(contentType)), body),
        Duration.ofMillis(5));
  }

  private void respondWith(String contentType, UnaryOperator<String> bodyForValue)
      throws Exception {
    when(http.send(any(), any()))
        .thenAnswer(
            invocation -> {
              Mutation mutation = invocation.getArgument(1);
              return exchange(contentType, bodyForValue.apply(mutation.value()));
            });
  }

  @Nested
  class Probe {

    @Test
    void shouldReplaceOriginalValueWithToken() throws Exception {
      InsertionPoint point = queryPoint();
      respondWith("text/html", value -> "<p>No results.</p>");

      rule.reflected(sample(point), point);

      ArgumentCaptor<Mutation> mutation = ArgumentCaptor.forClass(Mutation.class);
      verify(http).send(any(), mutation.capture());
      assertThat(mutation.getValue().value()).matches("wlhx[0-9a-f]{8}");
    }

    @Test
    void shouldStopWhenTokenIsNotReflected() throws Exception {
      InsertionPoint point = queryPoint();
      respondWith("text/html", value -> "<p>No results.</p>");

      rule.reflected(sample(point), point);

      verify(http, times(1)).send(any(), any());
    }

    @Test
    void shouldStopWhenResponseIsNotHtml() throws Exception {
      InsertionPoint point = queryPoint();
      respondWith("application/json", value -> "{\"query\":\"" + value + "\"}");

      rule.reflected(sample(point), point);

      verify(http, times(1)).send(any(), any());
    }
  }

  @Nested
  class Payload {

    static Stream<Arguments> vulnerablePages() {
      return Stream.of(
          Arguments.of("HTML text", (UnaryOperator<String>) v -> "<p>Results for: " + v + "</p>"),
          Arguments.of(
              "double-quoted attribute",
              (UnaryOperator<String>) v -> "<input name=\"q\" value=\"" + v + "\">"),
          Arguments.of(
              "single-quoted attribute",
              (UnaryOperator<String>) v -> "<input name=\"q\" value='" + v + "'>"),
          Arguments.of(
              "script string",
              (UnaryOperator<String>) v -> "<script>var searchTerm = \"" + v + "\";</script>"),
          Arguments.of(
              "partial encoding in attribute",
              (UnaryOperator<String>)
                  v -> "<input name=\"q\" value=\"" + angleBracketsOnly(v) + "\">"));
    }

    static Stream<Arguments> encodedPages() {
      return Stream.of(
          Arguments.of(
              "HTML text",
              (UnaryOperator<String>) v -> "<p>Results for: " + escapeHtml(v) + "</p>"),
          Arguments.of(
              "double-quoted attribute",
              (UnaryOperator<String>) v -> "<input name=\"q\" value=\"" + escapeHtml(v) + "\">"),
          Arguments.of(
              "single-quoted attribute",
              (UnaryOperator<String>) v -> "<input name=\"q\" value='" + escapeHtml(v) + "'>"),
          Arguments.of(
              "script string",
              (UnaryOperator<String>)
                  v -> "<script>var searchTerm = \"" + escapeJs(v) + "\";</script>"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("vulnerablePages")
    void shouldReportRawReflection(String name, UnaryOperator<String> page) throws Exception {
      InsertionPoint point = queryPoint();
      respondWith("text/html", page);

      rule.reflected(sample(point), point);

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding -> {
                assertThat(finding.type()).isEqualTo(VulnType.REFLECTED_XSS);
                assertThat(finding.location())
                    .isEqualTo(new FindingLocation.Parameter(point.key()));
                assertThat(finding.confidence()).isEqualTo(0.9);
                assertThat(finding.evidence()).contains("wlhx");
              });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("encodedPages")
    void shouldIgnoreEncodedReflection(String name, UnaryOperator<String> page) throws Exception {
      InsertionPoint point = queryPoint();
      respondWith("text/html", page);

      rule.reflected(sample(point), point);

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldPutPayloadAndReflectedFragmentInEvidence() throws Exception {
      InsertionPoint point = queryPoint();
      respondWith("text/html", v -> "<p>Results for: " + v + "</p>");

      rule.reflected(sample(point), point);

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding ->
                  assertThat(finding.evidence())
                      .matches(
                          "Unencoded reflection in HTML text with payload <wlhx[0-9a-f]{8}>:"
                              + " <p>Results for: <wlhx[0-9a-f]{8}></p>"));
    }

    @Test
    void shouldIgnoreAttackResponseThatIsNotHtml() throws Exception {
      InsertionPoint point = queryPoint();
      when(http.send(any(), any()))
          .thenAnswer(
              invocation -> {
                String value = invocation.<Mutation>getArgument(1).value();
                String contentType = value.contains("<") ? "text/plain" : "text/html";
                return exchange(contentType, "<p>Results for: " + value + "</p>");
              });

      rule.reflected(sample(point), point);

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldStopAfterFirstReportedPayload() throws Exception {
      InsertionPoint point = queryPoint();
      respondWith("text/html", v -> "<script>var searchTerm = \"" + v + "\";</script>");

      rule.reflected(sample(point), point);

      verify(http, times(2)).send(any(), any());
      assertThat(collector.findings()).hasSize(1);
    }
  }
}
