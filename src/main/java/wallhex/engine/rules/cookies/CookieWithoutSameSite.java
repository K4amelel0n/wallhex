package wallhex.engine.rules.cookies;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.Passive;
import wallhex.engine.rule.Rule;

@Vuln(VulnType.COOKIE_WITHOUT_SAMESITE)
public class CookieWithoutSameSite extends Rule {

  private static final double CONFIDENCE = 1.0;
  private static final Set<String> SAFE_VALUES = Set.of("strict", "lax");

  @Passive
  public void check(Sample sample) {
    Exchange exchange = sample.baseline();
    String host = exchange.request().uri().getHost();
    for (SetCookie cookie : SetCookie.live(exchange.response())) {
      problem(cookie)
          .ifPresent(
              problem ->
                  report(
                      new FindingLocation.Cookie(host, cookie.name()),
                      exchange,
                      problem + " in Set-Cookie: " + cookie.header(),
                      CONFIDENCE));
    }
  }

  private Optional<String> problem(SetCookie cookie) {
    Optional<String> sameSite = cookie.attribute("samesite");
    if (sameSite.isEmpty()) {
      return Optional.of("SameSite missing");
    }
    String value = sameSite.get();
    if (value.equalsIgnoreCase("none")) {
      return Optional.of("SameSite=None");
    }
    if (!SAFE_VALUES.contains(value.toLowerCase(Locale.ROOT))) {
      return Optional.of("SameSite=" + value + " is not Strict, Lax or None");
    }
    return Optional.empty();
  }
}
