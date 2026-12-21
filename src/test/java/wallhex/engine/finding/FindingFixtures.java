package wallhex.engine.finding;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import wallhex.engine.http.Exchange;
import wallhex.engine.model.EndpointKey;
import wallhex.engine.model.InsertionPointKey;
import wallhex.engine.model.Location;

public final class FindingFixtures {

  private FindingFixtures() {}

  public static Exchange exchange(String url) {
    return new Exchange(
        new Exchange.Request("GET", URI.create(url), Map.of("accept", "text/html"), null),
        new Exchange.Response(200, Map.of("content-type", List.of("text/html")), "<html></html>"),
        Duration.ofMillis(12));
  }

  public static FindingLocation.Host host(String host) {
    return new FindingLocation.Host(host);
  }

  public static FindingLocation.Cookie cookie(String host, String name) {
    return new FindingLocation.Cookie(host, name);
  }

  public static FindingLocation.Endpoint endpoint(String method, String path) {
    return new FindingLocation.Endpoint(new EndpointKey(method, path));
  }

  public static FindingLocation.Parameter parameter(String path, String name) {
    return new FindingLocation.Parameter(
        new InsertionPointKey(new EndpointKey("GET", path), Location.QUERY, name));
  }

  public static Finding finding(VulnType type, FindingLocation location, double confidence) {
    return new Finding(type, location, exchange("https://app.test/"), "evidence", confidence);
  }
}
