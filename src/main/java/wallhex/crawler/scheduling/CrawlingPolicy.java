package wallhex.crawler.scheduling;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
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
    return skipReason(task).isEmpty();
  }

  public Optional<SkipReason> skipReason(CrawlTask task) {
    return switch (task) {
      case ClickTask click -> skipReasonOfClick(click);
      case SubmitTask submit -> skipReasonOfSubmit(submit);
    };
  }

  private Optional<SkipReason> skipReasonOfSubmit(SubmitTask task) {
    if (task.depth() > config.maxDepth()) {
      return Optional.of(SkipReason.DEPTH);
    }
    String action = task.form().action();
    if (!isInScope(action)) {
      return Optional.of(SkipReason.OUT_OF_SCOPE);
    }
    String submitText = task.form().submit() == null ? "" : task.form().submit().text();
    String text = (submitText + " " + pathOf(action)).toLowerCase(Locale.ROOT);
    return hasExcludedKeyword(text) ? Optional.of(SkipReason.EXCLUDED_KEYWORD) : Optional.empty();
  }

  private boolean hasExcludedKeyword(String lowerCaseText) {
    return config.excludedKeywords().stream().anyMatch(lowerCaseText::contains);
  }

  private static String pathOf(String url) {
    try {
      String path = URI.create(url).getPath();
      return path == null ? "" : path;
    } catch (IllegalArgumentException e) {
      return "";
    }
  }

  private Optional<SkipReason> skipReasonOfClick(ClickTask task) {
    if (task.depth() > config.maxDepth()) {
      return Optional.of(SkipReason.DEPTH);
    }
    if (!isHrefInScope(task.action().href())) {
      return Optional.of(SkipReason.OUT_OF_SCOPE);
    }
    String text = task.action().expectedText().toLowerCase(Locale.ROOT);
    return hasExcludedKeyword(text) ? Optional.of(SkipReason.EXCLUDED_KEYWORD) : Optional.empty();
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
