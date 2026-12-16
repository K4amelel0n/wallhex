package wallhex.engine.rule;

import wallhex.engine.finding.Finding;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Reporter;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Http;

public abstract class Rule {

  private Http http;
  private Reporter reporter;

  void bind(Http http, Reporter reporter) {
    this.http = http;
    this.reporter = reporter;
  }

  protected Http http() {
    return this.http;
  }

  protected void report(Finding finding) {
    reporter.report(finding);
  }

  protected void report(
      FindingLocation location, Exchange exchange, String evidence, double confidence) {
    report(type(), location, exchange, evidence, confidence);
  }

  protected void report(
      VulnType type,
      FindingLocation location,
      Exchange exchange,
      String evidence,
      double confidence) {
    reporter.report(new Finding(type, location, exchange, evidence, confidence));
  }

  VulnType type() {
    return getClass().getAnnotation(Vuln.class).value();
  }
}
