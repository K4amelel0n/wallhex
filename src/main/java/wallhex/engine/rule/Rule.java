package wallhex.engine.rule;

import wallhex.engine.finding.Finding;
import wallhex.engine.finding.FindingCollector;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Http;

public abstract class Rule {

  private Http http;
  private FindingCollector collector;

  void bind(Http http, FindingCollector collector) {
    this.http = http;
    this.collector = collector;
  }

  protected Http http() {
    return this.http;
  }

  protected void report(Finding finding) {
    collector.report(finding);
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
    collector.report(new Finding(type, location, exchange, evidence, confidence));
  }

  VulnType type() {
    return getClass().getAnnotation(Vuln.class).value();
  }
}
