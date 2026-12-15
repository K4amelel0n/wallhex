package wallhex.engine.rules;

import java.io.IOException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Mutation;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.Param;
import wallhex.engine.rule.Rule;

@Vuln(VulnType.REFLECTED_XSS)
public class ReflectedXss extends Rule {

  private static final String TOKEN_PREFIX = "wlhx";

  private static final int FRAGMENT_MARGIN = 40;

  private static final double CONFIDENCE = 0.9;

  @Param
  public void reflected(Sample sample, InsertionPoint point)
      throws IOException, InterruptedException {
    String token = newToken();
    Exchange probe = http().send(point.request(), Mutation.setParam(point, token));
    if (!isReflectedInHtml(probe, token)) {
      return;
    }
    Set<ReflectionContext> contexts = ReflectionContext.find(probe.response().body(), token);
    for (ReflectionContext context : contexts) {
      for (String payload : context.payloads(token)) {
        if (checkPayload(context, payload, point)) {
          return;
        }
      }
    }
  }

  private boolean checkPayload(ReflectionContext context, String payload, InsertionPoint point)
      throws IOException, InterruptedException {
    Exchange attack = http().send(point.request(), Mutation.setParam(point, payload));
    if (!isReflectedInHtml(attack, payload)) {
      return false;
    }
    report(
        new FindingLocation.Parameter(point.key()),
        attack,
        "Unencoded reflection in "
            + context.label()
            + " with payload "
            + payload
            + ": "
            + fragment(attack.response().body(), payload),
        CONFIDENCE);
    return true;
  }

  private String fragment(String body, String payload) {
    int index = body.indexOf(payload);
    int start = Math.max(0, index - FRAGMENT_MARGIN);
    int end = Math.min(body.length(), index + payload.length() + FRAGMENT_MARGIN);
    return body.substring(start, end);
  }

  private String newToken() {
    return TOKEN_PREFIX + HexFormat.of().toHexDigits(ThreadLocalRandom.current().nextInt());
  }

  private boolean isReflectedInHtml(Exchange exchange, String token) {
    return isHtml(exchange.response()) && exchange.response().body().contains(token);
  }

  private boolean isHtml(Exchange.Response response) {
    List<String> values = response.headers().get("content-type");
    if (values == null || values.isEmpty()) {
      return false;
    }
    return values.getFirst().toLowerCase(Locale.ROOT).startsWith("text/html");
  }
}
