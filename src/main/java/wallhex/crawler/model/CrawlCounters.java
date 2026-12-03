package wallhex.crawler.model;

public record CrawlCounters(int executedTasks, int failedTasks, int reloadsAvoided) {

  public CrawlCounters {
    if (executedTasks < 0 || failedTasks < 0 || reloadsAvoided < 0) {
      throw new IllegalArgumentException("counters must not be negative");
    }
  }
}
