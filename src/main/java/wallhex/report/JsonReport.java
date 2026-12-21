package wallhex.report;

import java.util.List;
import tools.jackson.databind.json.JsonMapper;
import wallhex.engine.finding.Finding;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Severity;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;

public final class JsonReport implements ReportRenderer {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  @Override
  public String render(Report report) {
    List<Entry> entries = report.findings().stream().map(Entry::of).toList();
    return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(entries);
  }

  record Entry(
      String type,
      String title,
      String cwe,
      String owasp,
      Severity severity,
      String remediation,
      List<String> references,
      LocationEntry location,
      Exchange.Request request,
      Exchange.Response response,
      long elapsedMs,
      String evidence,
      double confidence) {

    static Entry of(Finding finding) {
      VulnType type = finding.type();
      Exchange exchange = finding.exchange();
      return new Entry(
          type.name(),
          type.title(),
          "CWE-" + type.cwe(),
          type.category().id() + " " + type.category().title(),
          type.severity(),
          type.remediation(),
          type.references(),
          LocationEntry.of(finding.location()),
          exchange.request(),
          exchange.response(),
          exchange.elapsed().toMillis(),
          finding.evidence(),
          finding.confidence());
    }
  }

  record LocationEntry(
      String level, String host, String method, String path, String parameterIn, String name) {

    static LocationEntry of(FindingLocation location) {
      return switch (location) {
        case FindingLocation.Host h -> new LocationEntry("host", h.host(), null, null, null, null);
        case FindingLocation.Cookie c ->
            new LocationEntry("cookie", c.host(), null, null, null, c.name());
        case FindingLocation.Endpoint e ->
            new LocationEntry(
                "endpoint", null, e.endpoint().method(), e.endpoint().path(), null, null);
        case FindingLocation.Parameter p ->
            new LocationEntry(
                "insertion-point",
                null,
                p.insertionPoint().endpoint().method(),
                p.insertionPoint().endpoint().path(),
                p.insertionPoint().location().name(),
                p.insertionPoint().name());
      };
    }
  }
}
