package wallhex.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import wallhex.crawler.browser.ElementTarget;
import wallhex.crawler.form.FormTarget;
import wallhex.crawler.graph.ClientGraph;
import wallhex.crawler.result.CrawlCounters;
import wallhex.crawler.result.CrawlResult;
import wallhex.crawler.result.ErrorKind;
import wallhex.crawler.result.ExecutionError;
import wallhex.crawler.scheduling.SkipReason;
import wallhex.crawler.task.ClickTask;
import wallhex.crawler.task.SubmitTask;

public class CrawlStatsFileTest {

  private static final String HOME = "http://app.test/";

  @TempDir Path dir;

  @Nested
  class WriteAndRead {

    @Test
    void shouldRoundTripCounters() throws IOException {
      Path file = dir.resolve("crawl-stats.json");

      CrawlStatsFile.write(resultWithFailures(), file);
      CrawlStats stats = CrawlStatsFile.read(file);

      assertEquals(Duration.ofSeconds(90).plusMillis(250), stats.duration());
      assertEquals(7, stats.executedTasks());
      assertEquals(2, stats.failedTasks());
      assertEquals(3, stats.reloadsAvoided());
      assertEquals(4, stats.pendingAtEnd());
      assertEquals(5, stats.skippedByPolicy());
    }

    @Test
    void shouldRoundTripSkippedByReason() throws IOException {
      Path file = dir.resolve("crawl-stats.json");

      CrawlStatsFile.write(resultWithFailures(), file);

      assertEquals(
          Map.of(SkipReason.DEPTH, 3, SkipReason.EXCLUDED_KEYWORD, 2),
          CrawlStatsFile.read(file).skippedByReason());
    }

    @Test
    void shouldRoundTripFailuresByKind() throws IOException {
      Path file = dir.resolve("crawl-stats.json");

      CrawlStatsFile.write(resultWithFailures(), file);

      assertEquals(
          Map.of(ErrorKind.CLICK_TIMEOUT, 1, ErrorKind.NO_OUTCOME, 1),
          CrawlStatsFile.read(file).failuresByKind());
    }

    @Test
    void shouldRoundTripFailures() throws IOException {
      Path file = dir.resolve("crawl-stats.json");

      CrawlStatsFile.write(resultWithFailures(), file);

      assertEquals(
          List.of(
              new CrawlStats.Failure(
                  ErrorKind.CLICK_TIMEOUT,
                  "click timed out",
                  "click 'Login' (#login) on http://app.test/"),
              new CrawlStats.Failure(
                  ErrorKind.NO_OUTCOME,
                  "executor reported no outcome",
                  "submit POST http://app.test/rest/login on http://app.test/")),
          CrawlStatsFile.read(file).failures());
    }

    @Test
    void shouldWriteDurationAsReadableText() throws IOException {
      Path file = dir.resolve("crawl-stats.json");

      CrawlStatsFile.write(resultWithFailures(), file);

      assertTrue(Files.readString(file).contains("\"PT1M30.25S\""));
    }

    @Test
    void shouldCreateMissingDirectories() throws IOException {
      Path file = dir.resolve("a/b/crawl-stats.json");

      CrawlStatsFile.write(resultWithFailures(), file);

      assertTrue(Files.exists(file));
    }
  }

  @Nested
  class SiblingOf {

    @Test
    void shouldResolveNextToRequestsFile() {
      assertEquals(
          dir.resolve("crawl-stats.json"), CrawlStatsFile.siblingOf(dir.resolve("requests.json")));
    }
  }

  private static CrawlResult resultWithFailures() {
    ClickTask click = new ClickTask(HOME, new ElementTarget("#login", "login", "Login"), 1);
    FormTarget form =
        new FormTarget("http://app.test/rest/login", "POST", null, List.of(), "form#f", null);
    SubmitTask submit = new SubmitTask(HOME, form, null, 1);
    return new CrawlResult(
        new ClientGraph(HOME),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        new CrawlCounters(
            7,
            2,
            3,
            4,
            5,
            Map.of(SkipReason.DEPTH, 3, SkipReason.EXCLUDED_KEYWORD, 2),
            Map.of(ErrorKind.CLICK_TIMEOUT, 1, ErrorKind.NO_OUTCOME, 1)),
        List.of(
            new ExecutionError(click, ErrorKind.CLICK_TIMEOUT, "click timed out"),
            new ExecutionError(submit, ErrorKind.NO_OUTCOME, "executor reported no outcome")),
        Duration.ofSeconds(90).plusMillis(250));
  }
}
