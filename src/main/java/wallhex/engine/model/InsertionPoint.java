package wallhex.engine.model;

import java.util.Objects;
import wallhex.crawler.capture.CapturedRequest;

public record InsertionPoint(
    CapturedRequest request, Location location, String name, String originalValue) {

  public InsertionPoint {
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(location, "location");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(originalValue, "originalValue");
  }

  public InsertionPointKey key() {
    return new InsertionPointKey(EndpointKey.of(request), location, name);
  }
}
