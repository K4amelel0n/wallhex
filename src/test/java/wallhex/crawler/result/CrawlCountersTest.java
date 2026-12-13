package wallhex.crawler.result;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.scheduling.SkipReason;

class CrawlCountersTest {

  private static CrawlCounters withFailures(int failedTasks, Map<ErrorKind, Integer> byKind) {
    return new CrawlCounters(failedTasks, failedTasks, 0, 0, 0, Map.of(), byKind);
  }

  private static CrawlCounters withSkipped(int skippedByPolicy, Map<SkipReason, Integer> byReason) {
    return new CrawlCounters(0, 0, 0, 0, skippedByPolicy, byReason, Map.of());
  }

  @Nested
  class FailuresByKind {

    @Test
    void shouldAcceptSumEqualToFailedTasks() {
      assertDoesNotThrow(
          () ->
              withFailures(
                  3, Map.of(ErrorKind.CLICK_TIMEOUT, 2, ErrorKind.TARGET_NOT_CLICKABLE, 1)));
    }

    @Test
    void shouldAcceptEmptyMapWithoutFailures() {
      assertDoesNotThrow(() -> withFailures(0, Map.of()));
    }

    @Test
    void shouldRejectSumDifferentFromFailedTasks() {
      assertThrows(
          IllegalArgumentException.class,
          () -> withFailures(2, Map.of(ErrorKind.CLICK_TIMEOUT, 1)));
    }

    @Test
    void shouldRejectMissingCountsWhenTasksFailed() {
      assertThrows(IllegalArgumentException.class, () -> withFailures(1, Map.of()));
    }

    @Test
    void shouldRejectNegativeCount() {
      assertThrows(
          IllegalArgumentException.class,
          () ->
              withFailures(
                  1, Map.of(ErrorKind.CLICK_TIMEOUT, 2, ErrorKind.TARGET_NOT_CLICKABLE, -1)));
    }

    @Test
    void shouldRejectNullMap() {
      assertThrows(IllegalArgumentException.class, () -> withFailures(0, null));
    }

    @Test
    void shouldRejectNullKind() {
      var byKind = new HashMap<ErrorKind, Integer>();
      byKind.put(null, 1);

      assertThrows(IllegalArgumentException.class, () -> withFailures(1, byKind));
    }

    @Test
    void shouldRejectNullCount() {
      var byKind = new HashMap<ErrorKind, Integer>();
      byKind.put(ErrorKind.CLICK_TIMEOUT, null);

      assertThrows(IllegalArgumentException.class, () -> withFailures(0, byKind));
    }

    @Test
    void shouldCopyMap() {
      var byKind = new HashMap<ErrorKind, Integer>();
      byKind.put(ErrorKind.CLICK_TIMEOUT, 1);

      var counters = withFailures(1, byKind);
      byKind.put(ErrorKind.CLICK_TIMEOUT, 5);

      assertEquals(Map.of(ErrorKind.CLICK_TIMEOUT, 1), counters.failuresByKind());
    }

    @Test
    void shouldReturnUnmodifiableMap() {
      var counters = withFailures(1, Map.of(ErrorKind.CLICK_TIMEOUT, 1));

      assertThrows(
          UnsupportedOperationException.class,
          () -> counters.failuresByKind().put(ErrorKind.NO_OUTCOME, 1));
    }
  }

  @Nested
  class SkippedByReason {

    @Test
    void shouldAcceptSumEqualToSkippedByPolicy() {
      assertDoesNotThrow(
          () -> withSkipped(3, Map.of(SkipReason.DEPTH, 2, SkipReason.OUT_OF_SCOPE, 1)));
    }

    @Test
    void shouldAcceptEmptyMapWithoutSkips() {
      assertDoesNotThrow(() -> withSkipped(0, Map.of()));
    }

    @Test
    void shouldRejectSumDifferentFromSkippedByPolicy() {
      assertThrows(
          IllegalArgumentException.class, () -> withSkipped(2, Map.of(SkipReason.DEPTH, 1)));
    }

    @Test
    void shouldRejectNegativeCount() {
      assertThrows(
          IllegalArgumentException.class,
          () -> withSkipped(1, Map.of(SkipReason.DEPTH, 2, SkipReason.OUT_OF_SCOPE, -1)));
    }

    @Test
    void shouldRejectNullMap() {
      assertThrows(IllegalArgumentException.class, () -> withSkipped(0, null));
    }

    @Test
    void shouldRejectNullReason() {
      var byReason = new HashMap<SkipReason, Integer>();
      byReason.put(null, 1);

      assertThrows(IllegalArgumentException.class, () -> withSkipped(1, byReason));
    }

    @Test
    void shouldCopyMap() {
      var byReason = new HashMap<SkipReason, Integer>();
      byReason.put(SkipReason.DEPTH, 1);

      var counters = withSkipped(1, byReason);
      byReason.put(SkipReason.DEPTH, 5);

      assertEquals(Map.of(SkipReason.DEPTH, 1), counters.skippedByReason());
    }
  }
}
