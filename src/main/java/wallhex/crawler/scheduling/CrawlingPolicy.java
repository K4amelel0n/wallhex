package wallhex.crawler.scheduling;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import wallhex.crawler.config.CrawlingConfig;
import wallhex.crawler.task.ClickTask;
import wallhex.crawler.task.CrawlTask;
import wallhex.crawler.task.SubmitTask;

public class CrawlingPolicy {

  private final CrawlingConfig config;

  public CrawlingPolicy(CrawlingConfig config) {
    this.config = config;
  }

  public boolean canSchedule(CrawlTask task) {
    return switch (task) {
      case ClickTask click -> canScheduleClick(click);
      case SubmitTask submit -> canScheduleSubmit(submit);
    };
  }

  private boolean canScheduleSubmit(SubmitTask task) {
    if (task.depth() > config.maxDepth()) {
      return false;
    }
    String action = task.form().action();
    if (!isInScope(action)) {
      return false;
    }
    String submitText = task.form().submit() == null ? "" : task.form().submit().text();
    String text = (submitText + " " + pathOf(action)).toLowerCase(Locale.ROOT);
    return config.excludedKeywords().stream().noneMatch(text::contains);
  }

  private static String pathOf(String url) {
    try {
      String path = URI.create(url).getPath();
      return path == null ? "" : path;
    } catch (IllegalArgumentException e) {
      return "";
    }
  }

  private boolean canScheduleClick(ClickTask task) {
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

  public boolean shouldStop(int statesCount, Duration elapsed) {

    return statesCount >= config.maxStates() || elapsed.compareTo(config.maxDuration()) >= 0;
  }
}
