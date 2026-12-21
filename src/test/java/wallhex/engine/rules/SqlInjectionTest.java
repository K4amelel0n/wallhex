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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.finding.Finding;
import wallhex.engine.finding.FindingCollector;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Http;
import wallhex.engine.http.Mutation;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Location;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.RuleRegistry;

public class SqlInjectionTest {

  private static final String URL = "http://app.test/rest/products/search?q=";

  private final Http http = mock(Http.class);
  private final FindingCollector collector = new FindingCollector();
  private final SqlInjection rule = new SqlInjection();

  SqlInjectionTest() {
    new RuleRegistry(List.of(rule), http, collector);
  }

  private static Exchange exchange(int status, String body) {
    return exchange(status, body, Duration.ofMillis(5));
  }

  private static Exchange exchange(int status, String body, Duration elapsed) {
    return new Exchange(
        new Exchange.Request("GET", URI.create(URL), Map.of(), null),
        new Exchange.Response(status, Map.of(), body),
        elapsed);
  }

  private static InsertionPoint queryPoint() {
    return queryPoint("");
  }

  private static InsertionPoint queryPoint(String originalValue) {
    return new InsertionPoint(
        new CapturedRequest(URL, "GET", null, "fetch"), Location.QUERY, "q", originalValue);
  }

  private static Sample sample(InsertionPoint point, Exchange baseline) {
    return new Sample(point.request(), baseline);
  }

  @Nested
  class ErrorBased {

    @Test
    void shouldReportSqlErrorAfterPayload() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(200, "[]");
      when(http.send(any(), any())).thenReturn(exchange(500, "SQLITE_ERROR: near \")\""));

      rule.errorBased(sample(point, baseline), point);

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding -> {
                assertThat(finding.type()).isEqualTo(VulnType.SQL_INJECTION);
                assertThat(finding.confidence()).isEqualTo(0.9);
              });
    }

    @Test
    void shouldIgnoreSignatureAlreadyInBaseline() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(500, "SQLITE_ERROR: near \")\"");
      when(http.send(any(), any())).thenReturn(exchange(500, "SQLITE_ERROR: near \")\""));

      rule.errorBased(sample(point, baseline), point);

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldReportNothingWhenResponseUnchanged() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(200, "[]");
      when(http.send(any(), any())).thenReturn(exchange(200, "[]"));

      rule.errorBased(sample(point, baseline), point);

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldAppendEachPayloadToOriginalValue() throws Exception {
      InsertionPoint point = queryPoint("books");
      Exchange baseline = exchange(200, "[]");
      when(http.send(any(), any())).thenReturn(exchange(200, "[]"));

      rule.errorBased(sample(point, baseline), point);

      ArgumentCaptor<Mutation> mutations = ArgumentCaptor.forClass(Mutation.class);
      verify(http, times(3)).send(any(), mutations.capture());
      assertThat(mutations.getAllValues())
          .map(Mutation::value)
          .containsExactly("books'", "books\"", "books')");
    }

    @Test
    void shouldStopAfterFirstMatchingPayload() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(200, "[]");
      when(http.send(any(), any())).thenReturn(exchange(500, "SQLITE_ERROR: near \")\""));

      rule.errorBased(sample(point, baseline), point);

      verify(http, times(1)).send(any(), any());
      assertThat(collector.findings()).hasSize(1);
    }
  }

  @Nested
  class BooleanBased {

    @Test
    void shouldReportWhenTrueMatchesBaselineAndFalseDoesNot() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(200, "x".repeat(100));
      when(http.send(any(), any())).thenReturn(exchange(200, "x".repeat(100)), exchange(200, ""));

      rule.booleanBased(sample(point, baseline), point);

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding -> {
                assertThat(finding.type()).isEqualTo(VulnType.SQL_INJECTION);
                assertThat(finding.confidence()).isEqualTo(0.7);
              });
      verify(http, times(2)).send(any(), any());
    }

    @Test
    void shouldReportNothingWhenBothMatchBaseline() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(200, "x".repeat(100));
      when(http.send(any(), any())).thenReturn(exchange(200, "x".repeat(100)));

      rule.booleanBased(sample(point, baseline), point);

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldReportNothingWhenBothDifferFromBaseline() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(200, "x".repeat(100));
      when(http.send(any(), any())).thenReturn(exchange(500, ""));

      rule.booleanBased(sample(point, baseline), point);

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldStopAfterFirstMatchingPair() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(200, "x".repeat(100));
      when(http.send(any(), any())).thenReturn(exchange(200, "x".repeat(100)), exchange(200, ""));

      rule.booleanBased(sample(point, baseline), point);

      verify(http, times(2)).send(any(), any());
      assertThat(collector.findings()).map(Finding::confidence).hasSize(1);
    }
  }

  @Nested
  class TimeBased {

    @Test
    void shouldReportWhenDelayedPayloadIsSlowAndControlIsFast() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(200, "[]", Duration.ofMillis(5));
      when(http.send(any(), any()))
          .thenReturn(
              exchange(200, "[]", Duration.ofSeconds(5)),
              exchange(200, "[]", Duration.ofMillis(5)));

      rule.timeBased(sample(point, baseline), point);

      assertThat(collector.findings())
          .singleElement()
          .satisfies(
              finding -> {
                assertThat(finding.type()).isEqualTo(VulnType.SQL_INJECTION);
                assertThat(finding.confidence()).isEqualTo(0.8);
              });
      verify(http, times(2)).send(any(), any());
    }

    @Test
    void shouldReportNothingWhenBothPayloadsAreFast() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(200, "[]", Duration.ofMillis(5));
      when(http.send(any(), any())).thenReturn(exchange(200, "[]", Duration.ofMillis(5)));

      rule.timeBased(sample(point, baseline), point);

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldReportNothingWhenBothPayloadsAreSlow() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(200, "[]", Duration.ofMillis(5));
      when(http.send(any(), any())).thenReturn(exchange(200, "[]", Duration.ofSeconds(5)));

      rule.timeBased(sample(point, baseline), point);

      assertThat(collector.findings()).isEmpty();
    }

    @Test
    void shouldStopAfterFirstMatchingPair() throws Exception {
      InsertionPoint point = queryPoint();
      Exchange baseline = exchange(200, "[]", Duration.ofMillis(5));
      when(http.send(any(), any()))
          .thenReturn(
              exchange(200, "[]", Duration.ofSeconds(5)),
              exchange(200, "[]", Duration.ofMillis(5)));

      rule.timeBased(sample(point, baseline), point);

      verify(http, times(2)).send(any(), any());
      assertThat(collector.findings()).hasSize(1);
    }

    @Test
    void shouldAppendEachPairPayloadToOriginalValue() throws Exception {
      InsertionPoint point = queryPoint("books");
      Exchange baseline = exchange(200, "[]", Duration.ofMillis(5));
      when(http.send(any(), any())).thenReturn(exchange(200, "[]", Duration.ofMillis(5)));

      rule.timeBased(sample(point, baseline), point);

      ArgumentCaptor<Mutation> mutations = ArgumentCaptor.forClass(Mutation.class);
      verify(http, times(18)).send(any(), mutations.capture());
      assertThat(mutations.getAllValues())
          .map(Mutation::value)
          .allSatisfy(value -> assertThat(value).startsWith("books"))
          .anySatisfy(value -> assertThat(value).contains(" AND "))
          .anySatisfy(value -> assertThat(value).contains(" OR "))
          .anySatisfy(value -> assertThat(value).contains("SELECT 1 WHERE "))
          .anySatisfy(value -> assertThat(value).contains("SLEEP(5)"))
          .anySatisfy(value -> assertThat(value).contains("pg_sleep(5)"))
          .anySatisfy(value -> assertThat(value).contains("RANDOMBLOB(100000000)"));
    }
  }
}
