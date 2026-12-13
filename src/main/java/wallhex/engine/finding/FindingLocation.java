package wallhex.engine.finding;

import java.util.Locale;
import java.util.Objects;
import wallhex.engine.model.EndpointKey;
import wallhex.engine.model.InsertionPointKey;

public sealed interface FindingLocation {

  record Host(String host) implements FindingLocation {

    public Host {
      Objects.requireNonNull(host, "host");
      if (host.isBlank()) {
        throw new IllegalArgumentException("host must not be blank");
      }
      host = host.toLowerCase(Locale.ROOT);
    }
  }

  record Cookie(String host, String name) implements FindingLocation {

    public Cookie {
      Objects.requireNonNull(host, "host");
      Objects.requireNonNull(name, "name");
      if (host.isBlank()) {
        throw new IllegalArgumentException("host must not be blank");
      }
      if (name.isBlank()) {
        throw new IllegalArgumentException("name must not be blank");
      }
      host = host.toLowerCase(Locale.ROOT);
    }
  }

  record Endpoint(EndpointKey endpoint) implements FindingLocation {

    public Endpoint {
      Objects.requireNonNull(endpoint, "endpoint");
    }
  }

  record Parameter(InsertionPointKey insertionPoint) implements FindingLocation {

    public Parameter {
      Objects.requireNonNull(insertionPoint, "insertionPoint");
    }
  }
}
