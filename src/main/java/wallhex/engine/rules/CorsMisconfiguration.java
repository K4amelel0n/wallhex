package wallhex.engine.rules;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Mutation;
import wallhex.engine.model.EndpointKey;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.Request;
import wallhex.engine.rule.Rule;

@Vuln(VulnType.CORS_MISCONFIGURATION)
public class CorsMisconfiguration extends Rule {

  private static final double CONFIDENCE = 1.0;
  private static final String UNTRUSTED_ORIGIN = "https://evil.example";
  private static final String NULL_ORIGIN = "null";
  private static final String ANY_ORIGIN = "*";

  @Request
  public void untrustedOrigin(Sample sample) throws IOException, InterruptedException {
    CapturedRequest request = sample.request();
    List<Probe> probes = new ArrayList<>();
    for (String origin : List.of(UNTRUSTED_ORIGIN, NULL_ORIGIN)) {
      probes.add(new Probe(origin, http().send(request, Mutation.addHeader("Origin", origin))));
    }

    Probe worst = probes.stream().max(Comparator.comparing(Probe::verdict)).orElseThrow();
    if (worst.verdict() == Verdict.NONE) {
      return;
    }

    report(
        worst.verdict().type,
        new FindingLocation.Endpoint(EndpointKey.of(request)),
        worst.exchange(),
        probes.stream().map(Probe::describe).collect(Collectors.joining("; ")),
        CONFIDENCE);
  }

  private enum Verdict {
    NONE(null),
    WILDCARD(VulnType.CORS_MISCONFIGURATION),
    REFLECTED(VulnType.CORS_MISCONFIGURATION),
    REFLECTED_WITH_CREDENTIALS(VulnType.CORS_MISCONFIGURATION_WITH_CREDENTIALS);

    private final VulnType type;

    Verdict(VulnType type) {
      this.type = type;
    }
  }

  private record Probe(String origin, Exchange exchange) {

    Verdict verdict() {
      String allowOrigin = allowOrigin();
      if (allowOrigin.equals(origin)) {
        return allowCredentials().equals("true")
            ? Verdict.REFLECTED_WITH_CREDENTIALS
            : Verdict.REFLECTED;
      }
      if (allowOrigin.equals(ANY_ORIGIN)) {
        return Verdict.WILDCARD;
      }
      return Verdict.NONE;
    }

    String describe() {
      String sent = "Origin: " + origin + " -> ";
      if (allowOrigin().isEmpty()) {
        return sent + "no ACAO";
      }
      String received = "ACAO: " + allowOrigin();
      if (!allowCredentials().isEmpty()) {
        received += ", ACAC: " + allowCredentials();
      }
      return sent + received;
    }

    private String allowOrigin() {
      return firstValue("access-control-allow-origin");
    }

    private String allowCredentials() {
      return firstValue("access-control-allow-credentials");
    }

    private String firstValue(String name) {
      List<String> values = exchange.response().headers().get(name);
      if (values == null || values.isEmpty()) {
        return "";
      }
      return values.getFirst().trim();
    }
  }
}
