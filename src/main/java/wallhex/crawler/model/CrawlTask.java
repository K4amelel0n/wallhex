package wallhex.crawler.model;

public record CrawlTask(String pageUrl, ElementTarget action, int depth) {

  public CrawlTask {
    if (pageUrl == null || pageUrl.isBlank()) {
      throw new IllegalArgumentException("pageUrl must not be blank");
    }
    if (action == null) {
      throw new IllegalArgumentException("action must not be null");
    }
  }

  public TaskKey key() {
    return new TaskKey(action.identityKey());
  }
}
