package wallhex.engine.model;

import java.util.Locale;
import java.util.Objects;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.surface.PathNormalizer;

public record EndpointKey(String method, String path) {

  public EndpointKey {
    Objects.requireNonNull(method, "method");
    Objects.requireNonNull(path, "path");
  }

  public static EndpointKey of(CapturedRequest request) {
    return new EndpointKey(
        request.method().toUpperCase(Locale.ROOT),
        PathNormalizer.normalize(RequestUrl.parse(request.url()).path()));
  }
}
