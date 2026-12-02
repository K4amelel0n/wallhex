package wallhex.crawler.policy;

import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.CrawlingConfig;

public class CrawlingPolicy {

  private final CrawlingConfig config;

  public CrawlingPolicy(CrawlingConfig config) {
    this.config = config;
  }

  public boolean canSchedule(CrawlTask task) {

    if (task.depth() > config.maxDepth()
        || config
            .excludedKeywords()
            .contains(task.action().expectedText().toLowerCase(Locale.ROOT))) return false;

    return !Arrays.stream(task.action().expectedText().split(" "))
        .map(String::toLowerCase)
        .anyMatch(config.excludedKeywords()::contains);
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
