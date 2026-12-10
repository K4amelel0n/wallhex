package wallhex.crawler.task;

import wallhex.crawler.browser.ElementTarget;

public record ClickTask(String pageUrl, ElementTarget action, int depth) implements CrawlTask {

  public ClickTask {
    if (pageUrl == null || pageUrl.isBlank()) {
      throw new IllegalArgumentException("pageUrl must not be blank");
    }
    if (action == null) {
      throw new IllegalArgumentException("action must not be null");
    }
  }

  @Override
  public TaskKey key() {
    return new TaskKey(TaskKind.CLICK, action.identityKey());
  }
}
