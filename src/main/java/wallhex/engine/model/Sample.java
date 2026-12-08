package wallhex.engine.model;

import java.util.Objects;
import wallhex.crawler.model.CapturedRequest;

public record Sample(CapturedRequest request) {

  public Sample {
    Objects.requireNonNull(request, "request");
  }
}
