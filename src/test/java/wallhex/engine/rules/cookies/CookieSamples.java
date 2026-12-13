package wallhex.engine.rules.cookies;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.http.Exchange;
import wallhex.engine.model.Sample;

final class CookieSamples {

  private CookieSamples() {}

  static Sample withSetCookie(String url, String... setCookies) {
    Exchange exchange =
        new Exchange(
            new Exchange.Request("GET", URI.create(url), Map.of(), null),
            new Exchange.Response(200, Map.of("set-cookie", List.of(setCookies)), ""),
            Duration.ofMillis(5));
    return new Sample(new CapturedRequest(url, "GET", null, "document"), exchange);
  }
}
