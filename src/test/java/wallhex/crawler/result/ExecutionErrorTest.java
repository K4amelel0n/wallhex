package wallhex.crawler.result;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.browser.ElementTarget;
import wallhex.crawler.task.ClickTask;
import wallhex.crawler.task.CrawlTask;

class ExecutionErrorTest {

  private static final CrawlTask TASK =
      new ClickTask("https://example.com/home", new ElementTarget("#buy", "buy", "Buy"), 1);

  @Nested
  class Validation {

    @Test
    void shouldRejectNullTask() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new ExecutionError(null, ErrorKind.CLICK_TIMEOUT, "timed out"));
    }

    @Test
    void shouldRejectNullKind() {
      assertThrows(
          IllegalArgumentException.class, () -> new ExecutionError(TASK, null, "timed out"));
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\n"})
    void shouldRejectBlankMessage(String message) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new ExecutionError(TASK, ErrorKind.CLICK_TIMEOUT, message));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ErrorKind.class)
    void shouldAcceptEveryKind(ErrorKind kind) {
      assertDoesNotThrow(() -> new ExecutionError(TASK, kind, "problem"));
    }
  }
}
