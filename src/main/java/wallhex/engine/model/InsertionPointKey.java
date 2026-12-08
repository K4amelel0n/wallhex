package wallhex.engine.model;

import java.util.Objects;

public record InsertionPointKey(EndpointKey endpoint, Location location, String name) {

  public InsertionPointKey {
    Objects.requireNonNull(endpoint, "endpoint");
    Objects.requireNonNull(location, "location");
    Objects.requireNonNull(name, "name");
  }
}
