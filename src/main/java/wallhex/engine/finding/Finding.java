package wallhex.engine.finding;

import java.util.Objects;
import wallhex.engine.http.Exchange;

public record Finding(
    VulnType type,
    FindingLocation location,
    Exchange exchange,
    String evidence,
    double confidence) {

  public Finding {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(location, "location");
    Objects.requireNonNull(exchange, "exchange");
    Objects.requireNonNull(evidence, "evidence");
    if (!(confidence >= 0.0 && confidence <= 1.0)) {
      throw new IllegalArgumentException("confidence must be between 0 and 1: " + confidence);
    }
  }
}
