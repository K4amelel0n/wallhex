package wallhex.crawler.graph;

import java.util.List;
import wallhex.crawler.browser.ElementTarget;

public record ReplayPath(String startUrl, List<ElementTarget> actions) {

  public ReplayPath {
    if (startUrl == null || startUrl.isBlank()) {
      throw new IllegalArgumentException("startUrl must not be blank");
    }
    if (actions == null) {
      throw new IllegalArgumentException("actions must not be null");
    }
    actions = List.copyOf(actions);
  }
}
