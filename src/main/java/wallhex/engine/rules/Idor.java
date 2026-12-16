package wallhex.engine.rules;

import java.io.IOException;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import wallhex.auth.Session;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Mutation;
import wallhex.engine.model.EndpointKey;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.InsertionPointExtractor;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.Request;
import wallhex.engine.rule.Rule;

@Vuln(VulnType.IDOR)
public class Idor extends Rule {

  private static final double CONFIDENCE = 0.8;
  private static final Pattern OBJECT_ID =
      Pattern.compile("\\d+|[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");

  private final Session otherSession;

  public Idor(Session otherSession) {
    this.otherSession = Objects.requireNonNull(otherSession, "otherSession");
  }

  @Request
  public void sameObjectForOtherAccount(Sample sample) throws IOException, InterruptedException {
    CapturedRequest request = sample.request();
    Exchange.Response owner = sample.baseline().response();
    if (!request.method().equalsIgnoreCase("GET")
        || !isSuccessful(owner)
        || !hasObjectId(request)) {
      return;
    }

    Exchange other = http().send(request, Mutation.withSession(otherSession));
    if (!isSameResponse(owner, other.response())) {
      return;
    }

    Exchange anonymous = http().send(request, Mutation.withSession(Session.anonymous()));
    if (isSameResponse(owner, anonymous.response())) {
      return;
    }

    report(
        new FindingLocation.Endpoint(EndpointKey.of(request)),
        other,
        "Second account got the same response as the crawl account (status "
            + owner.status()
            + "); without a session the response differs (status "
            + anonymous.response().status()
            + ")",
        CONFIDENCE);
  }

  private static boolean isSuccessful(Exchange.Response response) {
    return response.status() >= 200 && response.status() < 300;
  }

  private static boolean isSameResponse(Exchange.Response first, Exchange.Response second) {
    return first.status() == second.status() && first.body().equals(second.body());
  }

  private static boolean hasObjectId(CapturedRequest request) {
    return InsertionPointExtractor.extract(request).stream().anyMatch(Idor::isObjectId);
  }

  private static boolean isObjectId(InsertionPoint point) {
    boolean namesObject =
        switch (point.location()) {
          case PATH -> true;
          case QUERY -> point.name().toLowerCase(Locale.ROOT).endsWith("id");
          case FORM, JSON, HEADER, COOKIE -> false;
        };
    return namesObject && OBJECT_ID.matcher(point.originalValue()).matches();
  }
}
