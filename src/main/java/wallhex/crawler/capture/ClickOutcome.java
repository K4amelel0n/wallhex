package wallhex.crawler.capture;

import java.util.List;
import wallhex.crawler.browser.BrowserObservation;

public record ClickOutcome(
    List<CapturedRequest> requests,
    BrowserObservation before,
    BrowserObservation after,
    ClickEffect outcome) {

  public ClickOutcome {
    requests = List.copyOf(requests);
  }
}
