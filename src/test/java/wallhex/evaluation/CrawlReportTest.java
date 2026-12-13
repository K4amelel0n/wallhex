package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.result.ErrorKind;
import wallhex.crawler.scheduling.SkipReason;
import wallhex.surface.CrawlStats;

public class CrawlReportTest {

  private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

  @Nested
  class DurationOf {

    @Test
    void shouldSpanFirstToLastStart() {
      List<CapturedRequest> requests =
          List.of(requestAt(T0.plusSeconds(30)), requestAt(T0), requestAt(T0.plusSeconds(12)));

      assertEquals(Optional.of(Duration.ofSeconds(30)), CrawlReport.durationOf(requests));
    }

    @Test
    void shouldIgnoreRequestsWithoutStart() {
      List<CapturedRequest> requests =
          List.of(requestAt(null), requestAt(T0), requestAt(T0.plusSeconds(5)));

      assertEquals(Optional.of(Duration.ofSeconds(5)), CrawlReport.durationOf(requests));
    }

    @Test
    void shouldBeEmptyWithoutAnyStart() {
      assertEquals(Optional.empty(), CrawlReport.durationOf(List.of(requestAt(null))));
    }
  }

  @Nested
  class Section {

    @Test
    void shouldShowCountersFailuresAndBothDurations() {
      CrawlStats stats =
          new CrawlStats(
              Duration.ofSeconds(90).plusMillis(250),
              7,
              2,
              3,
              4,
              5,
              Map.of(SkipReason.DEPTH, 3, SkipReason.OUT_OF_SCOPE, 2),
              Map.of(ErrorKind.CLICK_TIMEOUT, 1, ErrorKind.NO_OUTCOME, 1),
              List.of());

      String section = CrawlReport.section(stats, Optional.of(Duration.ofSeconds(600)));

      assertTrue(section.startsWith("Crawl\n"));
      assertTrue(section.contains("executed tasks:    7"));
      assertTrue(section.contains("failed tasks:      2"));
      assertTrue(section.contains("reloads avoided:   3"));
      assertTrue(section.contains("pending at end:    4"));
      assertTrue(section.contains("skipped by policy: 5"));
      assertTrue(section.contains("DEPTH: 3"));
      assertTrue(section.contains("OUT_OF_SCOPE: 2"));
      assertTrue(section.contains("CLICK_TIMEOUT: 1"));
      assertTrue(section.contains("NO_OUTCOME: 1"));
      assertTrue(section.contains("duration wallhex:  90.250 s"));
      assertTrue(section.contains("duration zap:      600.000 s"));
    }

    @Test
    void shouldShowUnknownZapDurationWithoutHarTimestamps() {
      CrawlStats stats =
          new CrawlStats(Duration.ofSeconds(1), 0, 0, 0, 0, 0, Map.of(), Map.of(), List.of());

      String section = CrawlReport.section(stats, Optional.empty());

      assertTrue(section.contains("skipped by reason: none"));
      assertTrue(section.contains("failures by kind: none"));
      assertTrue(section.contains("duration zap:      unknown"));
    }
  }

  @Nested
  class SkippedLine {

    @Test
    void shouldMentionMissingStatsFile() {
      assertTrue(CrawlReport.SKIPPED_LINE.contains("crawl-stats.json"));
      assertTrue(CrawlReport.SKIPPED_LINE.contains("skipped"));
    }
  }

  private static CapturedRequest requestAt(Instant startedAt) {
    return new CapturedRequest("http://app.test/a", "GET", null, "", Map.of(), null, startedAt);
  }
}
