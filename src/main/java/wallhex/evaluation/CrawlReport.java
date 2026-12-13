package wallhex.evaluation;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.result.ErrorKind;
import wallhex.crawler.scheduling.SkipReason;
import wallhex.surface.CrawlStats;

public final class CrawlReport {

  public static final String SKIPPED_LINE =
      "Crawl section skipped: crawl-stats.json not found next to the requests file";

  private CrawlReport() {}

  public static Optional<Duration> durationOf(List<CapturedRequest> requests) {
    Instant first = null;
    Instant last = null;
    for (CapturedRequest request : requests) {
      Instant startedAt = request.startedAt();
      if (startedAt == null) {
        continue;
      }
      if (first == null || startedAt.isBefore(first)) {
        first = startedAt;
      }
      if (last == null || startedAt.isAfter(last)) {
        last = startedAt;
      }
    }
    return first == null ? Optional.empty() : Optional.of(Duration.between(first, last));
  }

  public static String section(CrawlStats stats, Optional<Duration> zapDuration) {
    StringBuilder out = new StringBuilder("Crawl\n");
    out.append("  executed tasks:    ").append(stats.executedTasks()).append('\n');
    out.append("  failed tasks:      ").append(stats.failedTasks()).append('\n');
    out.append("  reloads avoided:   ").append(stats.reloadsAvoided()).append('\n');
    out.append("  pending at end:    ").append(stats.pendingAtEnd()).append('\n');
    out.append("  skipped by policy: ").append(stats.skippedByPolicy()).append('\n');
    out.append("  skipped by reason:");
    if (stats.skippedByReason().isEmpty()) {
      out.append(" none\n");
    } else {
      out.append('\n');
      for (Map.Entry<SkipReason, Integer> entry :
          new TreeMap<>(stats.skippedByReason()).entrySet()) {
        out.append("    ")
            .append(entry.getKey())
            .append(": ")
            .append(entry.getValue())
            .append('\n');
      }
    }
    out.append("  failures by kind:");
    if (stats.failuresByKind().isEmpty()) {
      out.append(" none\n");
    } else {
      out.append('\n');
      for (Map.Entry<ErrorKind, Integer> entry : new TreeMap<>(stats.failuresByKind()).entrySet()) {
        out.append("    ")
            .append(entry.getKey())
            .append(": ")
            .append(entry.getValue())
            .append('\n');
      }
    }
    out.append("  duration wallhex:  ").append(format(stats.duration())).append('\n');
    out.append("  duration zap:      ")
        .append(zapDuration.map(CrawlReport::format).orElse("unknown"))
        .append('\n');
    return out.toString();
  }

  static String format(Duration duration) {
    return "%d.%03d s".formatted(duration.toSeconds(), duration.toMillisPart());
  }
}
