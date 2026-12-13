package wallhex.surface;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;
import wallhex.crawler.result.CrawlCounters;
import wallhex.crawler.result.CrawlResult;
import wallhex.crawler.result.ExecutionError;
import wallhex.crawler.task.ClickTask;
import wallhex.crawler.task.CrawlTask;
import wallhex.crawler.task.SubmitTask;

public final class CrawlStatsFile {

  public static final String FILE_NAME = "crawl-stats.json";

  private static final JsonMapper MAPPER =
      JsonMapper.builder()
          .disable(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS)
          .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
          .build();

  private CrawlStatsFile() {}

  public static Path siblingOf(Path requestsFile) {
    return requestsFile.toAbsolutePath().resolveSibling(FILE_NAME);
  }

  public static CrawlStats statsOf(CrawlResult result) {
    CrawlCounters counters = result.counters();
    return new CrawlStats(
        result.duration(),
        counters.executedTasks(),
        counters.failedTasks(),
        counters.reloadsAvoided(),
        counters.pendingAtEnd(),
        counters.skippedByPolicy(),
        counters.skippedByReason(),
        counters.failuresByKind(),
        result.failures().stream().map(CrawlStatsFile::failureOf).toList());
  }

  public static void write(CrawlResult result, Path file) throws IOException {
    Path parent = file.toAbsolutePath().getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }
    Files.writeString(
        file, MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(statsOf(result)));
  }

  public static CrawlStats read(Path file) throws IOException {
    return MAPPER.readValue(Files.readString(file), CrawlStats.class);
  }

  static String describe(CrawlTask task) {
    return switch (task) {
      case ClickTask click ->
          "click '%s' (%s) on %s"
              .formatted(click.action().expectedText(), click.action().selector(), click.pageUrl());
      case SubmitTask submit ->
          "submit %s %s on %s"
              .formatted(submit.form().method(), submit.form().action(), submit.pageUrl());
    };
  }

  private static CrawlStats.Failure failureOf(ExecutionError error) {
    return new CrawlStats.Failure(error.kind(), error.message(), describe(error.task()));
  }
}
