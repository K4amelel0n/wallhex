package wallhex.engine.rules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.model.EndpointKey;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.Passive;
import wallhex.engine.rule.Rule;

@Vuln(VulnType.MISSING_SECURITY_HEADERS)
public class MissingSecurityHeaders extends Rule {

  private static final double CONFIDENCE = 1.0;

  private static final Set<String> REFERRER_POLICIES =
      Set.of(
          "no-referrer",
          "no-referrer-when-downgrade",
          "same-origin",
          "origin",
          "strict-origin",
          "origin-when-cross-origin",
          "strict-origin-when-cross-origin",
          "unsafe-url");

  private static final Set<String> WEAK_REFERRER_POLICIES =
      Set.of("unsafe-url", "no-referrer-when-downgrade");

  @Passive
  public void check(Sample sample) {
    Exchange exchange = sample.baseline();
    Exchange.Response response = exchange.response();
    if (!isSuccessfulHtml(response)) {
      return;
    }

    List<String> missing = missingHeaders(response.headers());
    if (missing.isEmpty()) {
      return;
    }

    FindingLocation location = new FindingLocation.Endpoint(EndpointKey.of(sample.request()));
    report(location, exchange, "Missing: " + String.join(", ", missing), CONFIDENCE);
  }

  private boolean isSuccessfulHtml(Exchange.Response response) {
    return response.status() >= 200
        && response.status() < 300
        && firstValue(response.headers(), "content-type").startsWith("text/html");
  }

  private List<String> missingHeaders(Map<String, List<String>> headers) {
    String csp = firstValue(headers, "content-security-policy");
    List<String> missing = new ArrayList<>();
    if (csp.isEmpty()) {
      missing.add("Content-Security-Policy");
    }
    if (!firstValue(headers, "x-content-type-options").contains("nosniff")) {
      missing.add("X-Content-Type-Options");
    }
    if (!headers.containsKey("x-frame-options") && !csp.contains("frame-ancestors")) {
      missing.add("X-Frame-Options");
    }
    String referrerPolicy = effectiveReferrerPolicy(headers);
    if (referrerPolicy.isEmpty()) {
      missing.add("Referrer-Policy");
    } else if (WEAK_REFERRER_POLICIES.contains(referrerPolicy)) {
      missing.add("Referrer-Policy=" + referrerPolicy);
    }
    return missing;
  }

  private String effectiveReferrerPolicy(Map<String, List<String>> headers) {
    List<String> tokens =
        headers.getOrDefault("referrer-policy", List.of()).stream()
            .flatMap(value -> Arrays.stream(value.split(",")))
            .map(token -> token.trim().toLowerCase(Locale.ROOT))
            .filter(REFERRER_POLICIES::contains)
            .toList();
    return tokens.isEmpty() ? "" : tokens.getLast();
  }

  private String firstValue(Map<String, List<String>> headers, String name) {
    List<String> values = headers.get(name);
    if (values == null || values.isEmpty()) {
      return "";
    }
    return values.getFirst().toLowerCase(Locale.ROOT);
  }
}
