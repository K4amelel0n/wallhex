package wallhex.report;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import wallhex.engine.finding.Finding;
import wallhex.engine.finding.FindingFixtures;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;

final class ReportFixtures {

  static final Instant GENERATED_AT = Instant.parse("2026-12-21T10:15:30.123Z");
  static final String XSS = "<script>alert(1)</script>";

  private ReportFixtures() {}

  static Report report(Finding... findings) {
    return new Report("http://app.test", GENERATED_AT, List.of(findings), 2);
  }

  static Finding sqlInjection() {
    return new Finding(
        VulnType.SQL_INJECTION,
        FindingFixtures.parameter("/search", "q"),
        FindingFixtures.exchange("https://app.test/search?q=%27"),
        "SQL syntax error",
        0.9);
  }

  static Finding reflectedXss() {
    return new Finding(
        VulnType.REFLECTED_XSS,
        FindingFixtures.parameter("/search", "q"),
        new Exchange(
            new Exchange.Request(
                "POST", URI.create("https://app.test/search"), Map.of("x-probe", XSS), "q=" + XSS),
            new Exchange.Response(
                200, Map.of("content-type", List.of("text/html")), "<p>" + XSS + "</p>"),
            Duration.ofMillis(7)),
        "payload reflected: " + XSS,
        0.8);
  }
}
