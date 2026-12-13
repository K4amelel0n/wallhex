package wallhex.crawler.result;

import java.util.Map;
import wallhex.crawler.scheduling.SkipReason;

public record CrawlCounters(
    int executedTasks,
    int failedTasks,
    int reloadsAvoided,
    int pendingAtEnd,
    int skippedByPolicy,
    Map<SkipReason, Integer> skippedByReason,
    Map<ErrorKind, Integer> failuresByKind) {

  public CrawlCounters {
    if (executedTasks < 0
        || failedTasks < 0
        || reloadsAvoided < 0
        || pendingAtEnd < 0
        || skippedByPolicy < 0) {
      throw new IllegalArgumentException("counters must not be negative");
    }
    if (failuresByKind == null) {
      throw new IllegalArgumentException("failuresByKind must not be null");
    }
    int sum = 0;
    for (Map.Entry<ErrorKind, Integer> entry : failuresByKind.entrySet()) {
      if (entry.getKey() == null || entry.getValue() == null) {
        throw new IllegalArgumentException("failuresByKind must not contain nulls");
      }
      if (entry.getValue() < 0) {
        throw new IllegalArgumentException("failuresByKind must not contain negative counts");
      }
      sum += entry.getValue();
    }
    if (sum != failedTasks) {
      throw new IllegalArgumentException("failuresByKind must add up to failedTasks");
    }
    if (skippedByReason == null) {
      throw new IllegalArgumentException("skippedByReason must not be null");
    }
    int skippedSum = 0;
    for (Map.Entry<SkipReason, Integer> entry : skippedByReason.entrySet()) {
      if (entry.getKey() == null || entry.getValue() == null) {
        throw new IllegalArgumentException("skippedByReason must not contain nulls");
      }
      if (entry.getValue() < 0) {
        throw new IllegalArgumentException("skippedByReason must not contain negative counts");
      }
      skippedSum += entry.getValue();
    }
    if (skippedSum != skippedByPolicy) {
      throw new IllegalArgumentException("skippedByReason must add up to skippedByPolicy");
    }
    failuresByKind = Map.copyOf(failuresByKind);
    skippedByReason = Map.copyOf(skippedByReason);
  }
}
