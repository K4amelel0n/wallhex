package wallhex.crawler.worker;

import java.util.List;
import java.util.Set;
import wallhex.crawler.browser.ElementTarget;

public record CrawlState(String url, List<ElementTarget> path, Set<String> visibleKeys) {

  public CrawlState {
    if (url == null || url.isBlank()) {
      throw new IllegalArgumentException("url must not be blank");
    }
    path = List.copyOf(path);
    visibleKeys = Set.copyOf(visibleKeys);
  }
}
