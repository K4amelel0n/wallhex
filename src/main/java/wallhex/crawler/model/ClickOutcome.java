package wallhex.crawler.model;

import java.util.List;

public record ClickOutcome(
    List<CapturedRequest> requests,
    BrowserObservation before,
    BrowserObservation after,
    ClickEffect outcome) {

  public ClickOutcome {
    requests = List.copyOf(requests);
  }
}
