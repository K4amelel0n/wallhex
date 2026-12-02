package wallhex.crawler.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.graph.StateFingerprint;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ElementTarget;
import wallhex.crawler.model.TaskStatus;

class TaskQueueTest {

  private static final StateFingerprint HOME = state("https://example.com/home", "#menu");
  private static final StateFingerprint PRODUCTS = state("https://example.com/products", "#item");

  private TaskQueue queue;

  private static StateFingerprint state(String url, String... selectors) {
    return new StateFingerprint(url, Set.of(selectors));
  }

  private static CrawlTask task(StateFingerprint source, String selector, String identityKey) {
    return task(source, selector, identityKey, 1);
  }

  private static CrawlTask task(
      StateFingerprint source, String selector, String identityKey, int depth) {
    return new CrawlTask(source, new ElementTarget(selector, identityKey, ""), depth);
  }

  @BeforeEach
  void setUp() {
    queue = new TaskQueue();
  }

  @Nested
  class Enqueue {

    @Test
    void shouldAcceptNewTask() {
      assertTrue(queue.enqueue(task(HOME, "#a", "a")));
    }

    @Test
    void shouldMarkNewTaskAsPending() {
      CrawlTask task = task(HOME, "#a", "a");

      queue.enqueue(task);

      assertEquals(Optional.of(TaskStatus.PENDING), queue.statusOf(task));
    }

    @Test
    void shouldRejectSameStateAndIdentityKey() {
      queue.enqueue(task(HOME, "#a", "a"));

      assertFalse(queue.enqueue(task(HOME, "#a", "a")));
    }

    @Test
    void shouldHoldDuplicateOnlyOnce() {
      queue.enqueue(task(HOME, "#a", "a"));
      queue.enqueue(task(HOME, "#a", "a"));

      assertTrue(queue.dequeue().isPresent());
      assertTrue(queue.dequeue().isEmpty());
    }

    @Test
    void shouldRejectSameIdentityKeyWithDifferentSelectors() {
      queue.enqueue(task(HOME, ".add-to-basket:nth-of-type(1)", "add-to-basket"));

      assertFalse(queue.enqueue(task(HOME, ".add-to-basket:nth-of-type(2)", "add-to-basket")));
    }

    @Test
    void shouldAcceptSameIdentityKeyOnDifferentState() {
      queue.enqueue(task(HOME, "#a", "a"));

      assertTrue(queue.enqueue(task(PRODUCTS, "#a", "a")));
    }

    @Test
    void shouldRejectSameKeyWithDifferentDepthAndKeepFirstDepth() {
      queue.enqueue(task(HOME, "#a", "a", 2));

      assertFalse(queue.enqueue(task(HOME, "#a", "a", 4)));
      assertEquals(2, queue.dequeue().orElseThrow().depth());
    }

    @Test
    void shouldRejectKeyAfterTaskCompleted() {
      CrawlTask task = task(HOME, "#a", "a");
      queue.enqueue(task);
      queue.dequeue();
      queue.complete(task);

      assertFalse(queue.enqueue(task(HOME, "#a", "a")));
    }

    @Test
    void shouldRejectKeyAfterTaskFailed() {
      CrawlTask task = task(HOME, "#a", "a");
      queue.enqueue(task);
      queue.dequeue();
      queue.fail(task);

      assertFalse(queue.enqueue(task(HOME, "#a", "a")));
    }
  }

  @Nested
  class Dequeue {

    @Test
    void shouldReturnEmptyOnEmptyQueue() {
      assertTrue(queue.dequeue().isEmpty());
    }

    @Test
    void shouldReturnTasksInFifoOrder() {
      CrawlTask a = task(HOME, "#a", "a");
      CrawlTask b = task(HOME, "#b", "b");
      CrawlTask c = task(HOME, "#c", "c");
      queue.enqueue(a);
      queue.enqueue(b);
      queue.enqueue(c);

      assertEquals(Optional.of(a), queue.dequeue());
      assertEquals(Optional.of(b), queue.dequeue());
      assertEquals(Optional.of(c), queue.dequeue());
    }

    @Test
    void shouldMarkTaskAsRunning() {
      CrawlTask task = task(HOME, "#a", "a");
      queue.enqueue(task);

      queue.dequeue();

      assertEquals(Optional.of(TaskStatus.RUNNING), queue.statusOf(task));
    }

    @Test
    void shouldReturnNextTaskOnSecondCall() {
      CrawlTask a = task(HOME, "#a", "a");
      CrawlTask b = task(HOME, "#b", "b");
      queue.enqueue(a);
      queue.enqueue(b);
      queue.dequeue();

      assertEquals(Optional.of(b), queue.dequeue());
    }

    @Test
    void shouldIgnoreRejectedDuplicate() {
      CrawlTask a = task(HOME, "#a", "a");
      CrawlTask b = task(HOME, "#b", "b");
      queue.enqueue(a);
      queue.enqueue(a);
      queue.enqueue(b);

      assertEquals(Optional.of(a), queue.dequeue());
      assertEquals(Optional.of(b), queue.dequeue());
      assertTrue(queue.dequeue().isEmpty());
    }
  }

  @Nested
  class Complete {

    @Test
    void shouldMarkRunningTaskAsCompleted() {
      CrawlTask task = task(HOME, "#a", "a");
      queue.enqueue(task);
      queue.dequeue();

      queue.complete(task);

      assertEquals(Optional.of(TaskStatus.COMPLETED), queue.statusOf(task));
    }

    @Test
    void shouldRejectPendingTask() {
      CrawlTask task = task(HOME, "#a", "a");
      queue.enqueue(task);

      assertThrows(IllegalStateException.class, () -> queue.complete(task));
    }

    @Test
    void shouldRejectUnknownTask() {
      assertThrows(IllegalStateException.class, () -> queue.complete(task(HOME, "#a", "a")));
    }

    @Test
    void shouldRejectAlreadyCompletedTask() {
      CrawlTask task = task(HOME, "#a", "a");
      queue.enqueue(task);
      queue.dequeue();
      queue.complete(task);

      assertThrows(IllegalStateException.class, () -> queue.complete(task));
    }
  }

  @Nested
  class Fail {

    @Test
    void shouldMarkRunningTaskAsFailed() {
      CrawlTask task = task(HOME, "#a", "a");
      queue.enqueue(task);
      queue.dequeue();

      queue.fail(task);

      assertEquals(Optional.of(TaskStatus.FAILED), queue.statusOf(task));
    }

    @Test
    void shouldRejectPendingTask() {
      CrawlTask task = task(HOME, "#a", "a");
      queue.enqueue(task);

      assertThrows(IllegalStateException.class, () -> queue.fail(task));
    }

    @Test
    void shouldRejectUnknownTask() {
      assertThrows(IllegalStateException.class, () -> queue.fail(task(HOME, "#a", "a")));
    }

    @Test
    void shouldLetNextTaskRunAfterFailure() {
      CrawlTask a = task(HOME, "#a", "a");
      CrawlTask b = task(HOME, "#b", "b");
      queue.enqueue(a);
      queue.enqueue(b);
      queue.dequeue();
      queue.fail(a);

      assertEquals(Optional.of(b), queue.dequeue());
    }
  }

  @Nested
  class ExecutedCount {

    @Test
    void shouldBeZeroOnEmptyQueue() {
      assertEquals(0, queue.executedCount());
    }

    @Test
    void shouldNotCountPendingTasks() {
      queue.enqueue(task(HOME, "#a", "a"));
      queue.enqueue(task(HOME, "#b", "b"));

      assertEquals(0, queue.executedCount());
    }

    @Test
    void shouldCountRunningCompletedAndFailedTasks() {
      CrawlTask a = task(HOME, "#a", "a");
      CrawlTask b = task(HOME, "#b", "b");
      CrawlTask c = task(HOME, "#c", "c");
      queue.enqueue(a);
      queue.enqueue(b);
      queue.enqueue(c);
      queue.enqueue(task(HOME, "#d", "d"));
      queue.dequeue();
      queue.dequeue();
      queue.dequeue();
      queue.complete(a);
      queue.fail(b);

      assertEquals(3, queue.executedCount());
    }

    @Test
    void shouldNotCountRejectedDuplicate() {
      queue.enqueue(task(HOME, "#a", "a"));
      queue.enqueue(task(HOME, "#a", "a"));
      queue.dequeue();

      assertEquals(1, queue.executedCount());
    }
  }

  @Nested
  class StatusOf {

    @Test
    void shouldReturnEmptyForUnknownTask() {
      assertTrue(queue.statusOf(task(HOME, "#a", "a")).isEmpty());
    }

    @Test
    void shouldFollowFullLifecycle() {
      CrawlTask task = task(HOME, "#a", "a");

      queue.enqueue(task);
      assertEquals(Optional.of(TaskStatus.PENDING), queue.statusOf(task));

      queue.dequeue();
      assertEquals(Optional.of(TaskStatus.RUNNING), queue.statusOf(task));

      queue.complete(task);
      assertEquals(Optional.of(TaskStatus.COMPLETED), queue.statusOf(task));
    }
  }
}
