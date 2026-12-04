package wallhex.crawler.policy;

import java.net.URI;
import java.util.Locale;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.CrawlingConfig;

public class CrawlingPolicy {

  private final CrawlingConfig config;

  public CrawlingPolicy(CrawlingConfig config) {
    this.config = config;
  }

  public boolean canSchedule(CrawlTask task) {
    if (task.depth() > config.maxDepth()) {
      return false;
    }
    if (!isHrefInScope(task.action().href())) {
      return false;
    }
    String text = task.action().expectedText().toLowerCase(Locale.ROOT);
    return config.excludedKeywords().stream().noneMatch(text::contains);
  }

  private boolean isHrefInScope(String href) {
    if (href == null || href.isBlank()) {
      return true;
    }
    try {
      String scheme = URI.create(href).getScheme();
      boolean web = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
      return !web || isInScope(href);
    } catch (IllegalArgumentException e) {
      return true;
    }
  }

  public boolean isInScope(String url) {

    try {
      String host = URI.create(url).getHost();

      if (host == null) return false;

      return config.allowedHosts().contains(host.toLowerCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  public boolean shouldStop(int statesCount, int executedActions) {

    return statesCount >= config.maxStates() || executedActions >= config.maxActions();
  }
}
