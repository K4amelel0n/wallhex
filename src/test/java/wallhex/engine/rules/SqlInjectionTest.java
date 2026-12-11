package wallhex.engine.rules;

import static org.mockito.Mockito.mock;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.finding.Reporter;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Http;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Location;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.RuleRegistry;

public class SqlInjectionTest {

  private static final String URL = "http://app.test/rest/products/search?q=";

  private final Http http = mock(Http.class);
  private final Reporter reporter = new Reporter();
  private final SqlInjection rule = new SqlInjection();

  SqlInjectionTest() {
    new RuleRegistry(List.of(rule), http, reporter);
  }

  private static Exchange exchange(int status, String body) {
    return new Exchange(
        new Exchange.Request("GET", URI.create(URL), Map.of(), null),
        new Exchange.Response(status, Map.of(), body),
        Duration.ofMillis(5));
  }

  private static InsertionPoint queryPoint() {
    return new InsertionPoint(
        new CapturedRequest(URL, "GET", null, "fetch"), Location.QUERY, "q", "");
  }

  private static Sample sample(InsertionPoint point, Exchange baseline) {
    return new Sample(point.request(), baseline);
  }

  @Nested
  class Check {

    @Disabled
    @Test
    void shouldReportSqlErrorAfterPayload() {}

    @Disabled
    @Test
    void shouldIgnoreSignatureAlreadyInBaseline() {}

    @Disabled
    @Test
    void shouldReportNothingWhenResponseUnchanged() {}

    @Disabled
    @Test
    void shouldReportOncePerParameter() {}
  }
}
