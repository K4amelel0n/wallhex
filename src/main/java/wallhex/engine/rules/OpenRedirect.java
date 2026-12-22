package wallhex.engine.rules;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Mutation;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.Param;
import wallhex.engine.rule.Rule;

@Vuln(VulnType.OPEN_REDIRECT)
public class OpenRedirect extends Rule {

  static final String UNTRUSTED_HOST = "evil.example";

  private static final double CONFIDENCE = 1.0;

  @Param
  public void redirected(Sample sample, InsertionPoint point)
      throws IOException, InterruptedException {
    for (String payload : payloads(point)) {
      Exchange attack = http().send(point.request(), Mutation.setParam(point, payload));
      Optional<String> location = untrustedLocation(attack);
      if (location.isPresent()) {
        report(
            new FindingLocation.Parameter(point.key()),
            attack,
            "Redirect with payload "
                + payload
                + ": "
                + attack.response().status()
                + " Location: "
                + location.get(),
            CONFIDENCE);
        return;
      }
    }
  }

  private List<String> payloads(InsertionPoint point) {
    return List.of(
        "https://" + UNTRUSTED_HOST,
        "//" + UNTRUSTED_HOST,
        "https://" + UNTRUSTED_HOST + "/?" + point.originalValue());
  }

  private Optional<String> untrustedLocation(Exchange exchange) {
    int status = exchange.response().status();
    if (status < 300 || status > 399) {
      return Optional.empty();
    }
    List<String> values = exchange.response().headers().get("location");
    if (values == null || values.isEmpty()) {
      return Optional.empty();
    }
    String location = values.getFirst();
    return pointsToUntrustedHost(exchange.request().uri(), location)
        ? Optional.of(location)
        : Optional.empty();
  }

  private boolean pointsToUntrustedHost(URI requestUri, String location) {
    try {
      String host = requestUri.resolve(location.trim()).getHost();
      return host != null && host.toLowerCase(Locale.ROOT).equals(UNTRUSTED_HOST);
    } catch (IllegalArgumentException e) {
      return false;
    }
  }
}
