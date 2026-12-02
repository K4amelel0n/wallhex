package wallhex.crawler.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.graph.StateFingerprint;

class ExecutionResultTest {

  private static final BrowserObservation OBSERVATION =
      new BrowserObservation("https://example.com/cart", "<html></html>", List.of());
  private static final ActionResult ACTION = new ActionResult(List.of());
  private static final ExecutionError ERROR =
      new ExecutionError(
          new CrawlTask(
              new StateFingerprint("https://example.com/home", Set.of("#menu")),
              new ElementTarget("#buy", "buy", "Buy"),
              1),
          ErrorKind.TARGET_NOT_CLICKABLE,
          "not visible");

  private static String describe(ExecutionResult result) {
    return switch (result) {
      case ExecutionResult.Success success -> "success";
      case ExecutionResult.Failure failure -> "failure";
    };
  }

  @Nested
  class Success {

    @Test
    void shouldRejectNullObservation() {
      assertThrows(
          IllegalArgumentException.class, () -> new ExecutionResult.Success(null, ACTION, false));
    }

    @Test
    void shouldRejectNullActionResult() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new ExecutionResult.Success(OBSERVATION, null, false));
    }

    @Test
    void shouldKeepReachedWithoutReloadFlag() {
      assertTrue(new ExecutionResult.Success(OBSERVATION, ACTION, true).reachedWithoutReload());
    }

    @Test
    void shouldAcceptValidValues() {
      assertDoesNotThrow(() -> new ExecutionResult.Success(OBSERVATION, ACTION, false));
    }
  }

  @Nested
  class Failure {

    @Test
    void shouldRejectNullError() {
      assertThrows(IllegalArgumentException.class, () -> new ExecutionResult.Failure(null));
    }

    @Test
    void shouldKeepError() {
      assertEquals(ERROR, new ExecutionResult.Failure(ERROR).error());
    }
  }

  @Nested
  class Switching {

    @Test
    void shouldHandleSuccess() {
      assertEquals("success", describe(new ExecutionResult.Success(OBSERVATION, ACTION, false)));
    }

    @Test
    void shouldHandleFailure() {
      assertEquals("failure", describe(new ExecutionResult.Failure(ERROR)));
    }
  }
}
