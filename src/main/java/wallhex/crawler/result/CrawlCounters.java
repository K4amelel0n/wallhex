package wallhex.crawler.result;

public record CrawlCounters(
    int executedTasks, int failedTasks, int reloadsAvoided, int pendingAtEnd, int skippedByPolicy) {

  public CrawlCounters {
    if (executedTasks < 0
        || failedTasks < 0
        || reloadsAvoided < 0
        || pendingAtEnd < 0
        || skippedByPolicy < 0) {
      throw new IllegalArgumentException("counters must not be negative");
    }
  }
}
