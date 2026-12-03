package wallhex.crawler.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.graph.ReplayPlan;
import wallhex.crawler.graph.StateFingerprint;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ElementTarget;
import wallhex.crawler.model.ErrorKind;
import wallhex.crawler.model.ExecutionError;
import wallhex.crawler.model.ExecutionResult;

class TaskExecutorTest {

  private static final StateFingerprint HOME =
      new StateFingerprint("https://example.com/home", Set.of("#menu"));
  private static final CrawlTask TASK = new CrawlTask(HOME, new ElementTarget("#a", "a", "A"), 0);
  private static final ReplayPlan PLAN = new ReplayPlan(HOME, HOME.url(), List.of());

  @Nested
  class FakeExecutor {

    @Test
    void shouldWorkWithoutPlaywright() {
      TaskExecutor fake =
          new TaskExecutor() {
            @Override
            public BrowserObservation open(String url) {
              return new BrowserObservation(url, "", List.of());
            }

            @Override
            public ExecutionResult execute(CrawlTask task, ReplayPlan plan) {
              return new ExecutionResult.Failure(
                  new ExecutionError(task, ErrorKind.CLICK_TIMEOUT, "fake failure"));
            }

            @Override
            public void close() {}
          };

      ExecutionResult result = fake.execute(TASK, PLAN);

      var failure = assertInstanceOf(ExecutionResult.Failure.class, result);
      assertEquals(TASK, failure.error().task());
    }
  }
}
