package wallhex.report;

import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import wallhex.engine.finding.Finding;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.OwaspCategory;
import wallhex.engine.finding.Severity;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;

public record ReportView(
    String target,
    String generatedAt,
    int total,
    int failedTasks,
    List<SeverityCount> severities,
    List<CategoryCount> categories,
    List<FindingView> findings) {

  public ReportView {
    severities = List.copyOf(severities);
    categories = List.copyOf(categories);
    findings = List.copyOf(findings);
  }

  static final int MAX_BODY_CHARS = 4000;

  public record SeverityCount(String name, String cssClass, long count) {}

  public record CategoryCount(String id, String title, String url, long count) {}

  public record Header(String name, String value) {}

  public record FindingView(
      String anchor,
      int number,
      String title,
      String type,
      String severity,
      String cssClass,
      String cwe,
      String cweUrl,
      String owasp,
      String owaspUrl,
      String location,
      String evidence,
      String confidence,
      String remediation,
      String method,
      String uri,
      List<Header> requestHeaders,
      String requestBody,
      int status,
      List<Header> responseHeaders,
      String responseBody,
      long elapsedMs) {

    public FindingView {
      requestHeaders = List.copyOf(requestHeaders);
      responseHeaders = List.copyOf(responseHeaders);
    }
  }

  static ReportView of(Report report) {
    List<Finding> findings = report.findings();
    return new ReportView(
        report.target(),
        DateTimeFormatter.ISO_INSTANT.format(report.generatedAt().truncatedTo(ChronoUnit.SECONDS)),
        findings.size(),
        report.failedTasks(),
        severities(findings),
        categories(findings),
        IntStream.range(0, findings.size())
            .mapToObj(i -> finding(i + 1, findings.get(i)))
            .toList());
  }

  private static List<SeverityCount> severities(List<Finding> findings) {
    Map<Severity, Long> counts =
        findings.stream()
            .collect(Collectors.groupingBy(f -> f.type().severity(), Collectors.counting()));
    return Arrays.stream(Severity.values())
        .sorted(Comparator.reverseOrder())
        .map(s -> new SeverityCount(s.name(), cssClass(s), counts.getOrDefault(s, 0L)))
        .toList();
  }

  private static List<CategoryCount> categories(List<Finding> findings) {
    Map<OwaspCategory, Long> counts =
        findings.stream()
            .collect(Collectors.groupingBy(f -> f.type().category(), Collectors.counting()));
    return Arrays.stream(OwaspCategory.values())
        .filter(counts::containsKey)
        .map(c -> new CategoryCount(c.id(), c.title(), c.url(), counts.get(c)))
        .toList();
  }

  private static FindingView finding(int number, Finding finding) {
    VulnType type = finding.type();
    Exchange.Request request = finding.exchange().request();
    Exchange.Response response = finding.exchange().response();
    return new FindingView(
        "finding-" + number,
        number,
        type.title(),
        type.name(),
        type.severity().name(),
        cssClass(type.severity()),
        "CWE-" + type.cwe(),
        type.references().get(0),
        type.category().id() + " " + type.category().title(),
        type.category().url(),
        location(finding.location()),
        finding.evidence(),
        String.format(Locale.ROOT, "%.2f", finding.confidence()),
        type.remediation(),
        request.method(),
        request.uri().toString(),
        headers(request.headers(), Function.identity()),
        request.body() == null ? "" : truncate(request.body()),
        response.status(),
        headers(response.headers(), values -> String.join(", ", values)),
        truncate(response.body()),
        finding.exchange().elapsed().toMillis());
  }

  static String location(FindingLocation location) {
    return switch (location) {
      case FindingLocation.Host h -> "host " + h.host();
      case FindingLocation.Cookie c -> "cookie " + c.name() + " on " + c.host();
      case FindingLocation.Endpoint e -> e.endpoint().method() + " " + e.endpoint().path();
      case FindingLocation.Parameter p ->
          p.insertionPoint().endpoint().method()
              + " "
              + p.insertionPoint().endpoint().path()
              + ", "
              + p.insertionPoint().location().name().toLowerCase(Locale.ROOT)
              + " parameter "
              + p.insertionPoint().name();
    };
  }

  static String truncate(String body) {
    if (body.length() <= MAX_BODY_CHARS) {
      return body;
    }
    return body.substring(0, MAX_BODY_CHARS)
        + "\n... truncated, "
        + MAX_BODY_CHARS
        + " of "
        + body.length()
        + " characters shown";
  }

  private static <V> List<Header> headers(Map<String, V> headers, Function<V, String> value) {
    return headers.entrySet().stream()
        .sorted(Map.Entry.comparingByKey())
        .map(e -> new Header(e.getKey(), value.apply(e.getValue())))
        .toList();
  }

  private static String cssClass(Severity severity) {
    return severity.name().toLowerCase(Locale.ROOT);
  }
}
