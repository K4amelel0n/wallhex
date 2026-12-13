package wallhex.engine.rules.cookies;

import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.Passive;
import wallhex.engine.rule.Rule;

@Vuln(VulnType.COOKIE_WITHOUT_SECURE)
public class CookieWithoutSecure extends Rule {

  private static final double CONFIDENCE = 1.0;

  @Passive
  public void check(Sample sample) {
    Exchange exchange = sample.baseline();
    if (!"https".equalsIgnoreCase(exchange.request().uri().getScheme())) {
      return;
    }
    String host = exchange.request().uri().getHost();
    for (SetCookie cookie : SetCookie.live(exchange.response())) {
      if (!cookie.has("secure")) {
        report(
            new FindingLocation.Cookie(host, cookie.name()),
            exchange,
            "Set-Cookie: " + cookie.header(),
            CONFIDENCE);
      }
    }
  }
}
