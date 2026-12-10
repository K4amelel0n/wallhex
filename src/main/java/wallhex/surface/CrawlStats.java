package wallhex.surface;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import wallhex.crawler.result.ErrorKind;

public record CrawlStats(
    Duration duration,
    int executedTasks,
    int failedTasks,
    int reloadsAvoided,
    int pendingAtEnd,
    int skippedByPolicy,
    Map<ErrorKind, Integer> failuresByKind,
    List<Failure> failures) {

  public CrawlStats {
    failuresByKind = failuresByKind == null ? Map.of() : Map.copyOf(failuresByKind);
    failures = failures == null ? List.of() : List.copyOf(failures);
  }

  public record Failure(ErrorKind kind, String message, String task) {}
}
