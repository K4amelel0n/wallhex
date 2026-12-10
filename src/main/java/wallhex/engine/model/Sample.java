package wallhex.engine.model;

import java.util.Objects;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.http.Exchange;

public record Sample(CapturedRequest request, Exchange baseline) {

  public Sample {
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(baseline, "baseline");
  }
}
