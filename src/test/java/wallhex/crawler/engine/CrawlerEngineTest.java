package wallhex.crawler.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.model.CrawlResult;
import wallhex.crawler.model.CrawlingConfig;
import wallhex.crawler.model.ErrorKind;
import wallhex.crawler.policy.CrawlingPolicy;

class CrawlerEngineTest {

  private static CrawlResult crawl(FakeTaskExecutor fake) {
    return crawl(fake, CrawlingConfig.forRoot(fake.rootUrl()));
  }

  private static CrawlResult crawl(FakeTaskExecutor fake, CrawlingConfig config) {
    return new CrawlerEngine(fake, new CrawlingPolicy(config), fake.rootUrl()).crawl();
  }

  private static CrawlingConfig limits(int maxDepth, int maxStates, int maxActions) {
    return new CrawlingConfig(
        maxDepth,
        maxStates,
        maxActions,
        Set.of("example.com"),
        CrawlingConfig.DEFAULT_EXCLUDED_KEYWORDS);
  }

  private static FakeTaskExecutor fourStateApp() {
    return new FakeTaskExecutor()
        .page("home", "/home", "a", "b", "c")
        .page("A", "/a")
        .page("B", "/b")
        .page("C", "/c")
        .link("home", "a", "A")
        .link("home", "b", "B")
        .link("home", "c", "C");
  }

  @Nested
  class Constructor {

    @Test
    void shouldRejectNullExecutor() {
      var policy = new CrawlingPolicy(CrawlingConfig.forRoot("https://example.com/"));

      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlerEngine(null, policy, "https://example.com/"));
    }

    @Test
    void shouldRejectNullPolicy() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlerEngine(new FakeTaskExecutor(), null, "https://example.com/"));
    }

    @Test
    void shouldRejectBlankRootUrl() {
      var policy = new CrawlingPolicy(CrawlingConfig.forRoot("https://example.com/"));

      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlerEngine(new FakeTaskExecutor(), policy, " "));
    }
  }

  @Nested
  class Discovery {

    @Test
    void shouldDiscoverAtLeastFourStates() {
      var result = crawl(fourStateApp());

      assertEquals(4, result.graph().stateCount());
      assertEquals(3, result.counters().executedTasks());
      assertEquals(0, result.counters().failedTasks());
    }

    @Test
    void shouldRegisterEdgeToKnownState() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "a", "b")
              .page("A", "/a", "toB")
              .page("B", "/home", "d")
              .page("D", "/home")
              .link("home", "a", "A")
              .link("home", "b", "B")
              .link("A", "toB", "B")
              .link("B", "d", "D");

      var result = crawl(fake);

      assertEquals(4, result.graph().stateCount());
      assertEquals(fake.state("B"), result.graph().replayPlan(fake.state("D")).startState());
    }

    @Test
    void shouldNotScheduleTasksOfKnownStateAgain() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "a")
              .page("A", "/a", "back")
              .link("home", "a", "A")
              .link("A", "back", "home");

      var result = crawl(fake);

      assertEquals(2, result.graph().stateCount());
      assertEquals(2, result.counters().executedTasks());
      assertEquals(1, fake.executionsOf("home", "a").size());
      assertEquals(1, fake.executionsOf("A", "back").size());
    }

    @Test
    void shouldHandleButtonThatKeepsTheState() {
      var fake = new FakeTaskExecutor().page("home", "/home", "noop");

      var result = crawl(fake);

      assertEquals(1, result.graph().stateCount());
      assertEquals(1, result.counters().executedTasks());
    }

    @Test
    void shouldSkipExcludedKeywords() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "a", "logout")
              .page("A", "/a")
              .link("home", "a", "A");

      var result = crawl(fake);

      assertEquals(1, result.counters().executedTasks());
      assertTrue(fake.executionsOf("home", "logout").isEmpty());
    }

    @Test
    void shouldNotExploreOutOfScopeStates() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "a")
              .page("other", "https://other.com/x", "x")
              .page("next", "https://other.com/y")
              .link("home", "a", "other")
              .link("other", "x", "next");

      var result = crawl(fake);

      assertEquals(2, result.graph().stateCount());
      assertEquals(1, result.counters().executedTasks());
    }
  }

  @Nested
  class Requests {

    @Test
    void shouldCollectRequestsWithProducingTask() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "load")
              .link("home", "load", "home")
              .request("home", "load", "/api/items")
              .request("home", "load", "/api/users");

      var result = crawl(fake);

      assertEquals(2, result.requests().size());
      assertEquals("load", result.requests().get(0).task().action().identityKey());
      assertEquals("https://example.com/api/items", result.requests().get(0).request().url());
      assertEquals("https://example.com/api/users", result.requests().get(1).request().url());
    }

    @Test
    void shouldKeepDuplicatedRequestsFromDifferentTasks() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "a", "b")
              .request("home", "a", "/api/same")
              .request("home", "b", "/api/same");

      var result = crawl(fake);

      assertEquals(2, result.requests().size());
    }
  }

  @Nested
  class Failures {

    @Test
    void shouldContinueAfterFailedTask() {
      var fake = fourStateApp().fail("home", "a", ErrorKind.TARGET_NOT_CLICKABLE);

      var result = crawl(fake);

      assertEquals(3, result.counters().executedTasks());
      assertEquals(1, result.counters().failedTasks());
      assertEquals(3, result.graph().stateCount());
    }

    @Test
    void shouldNotRetryOtherErrorKinds() {
      var fake = fourStateApp().fail("home", "a", ErrorKind.CLICK_TIMEOUT);

      crawl(fake);

      assertEquals(1, fake.executionsOf("home", "a").size());
    }
  }

  @Nested
  class EntryNotAddressable {

    private FakeTaskExecutor app() {
      return new FakeTaskExecutor()
          .page("home", "/home", "open")
          .page("M", "/m", "deep")
          .page("D", "/d")
          .link("home", "open", "M")
          .link("M", "deep", "D");
    }

    @Test
    void shouldRetryOnceWithPlanFromRoot() {
      var fake = app().rejectEntry("M");

      var result = crawl(fake);

      var attempts = fake.executionsOf("M", "deep");
      assertEquals(2, attempts.size());
      assertEquals(fake.state("M"), attempts.get(0).plan().startState());
      assertEquals(fake.state("home"), attempts.get(1).plan().startState());
      assertEquals(1, attempts.get(1).plan().actions().size());
      assertEquals(0, result.counters().failedTasks());
      assertEquals(3, result.graph().stateCount());
    }

    @Test
    void shouldFailTaskWhenRetryFailsToo() {
      var fake = app().fail("M", "deep", ErrorKind.ENTRY_NOT_ADDRESSABLE);

      var result = crawl(fake);

      assertEquals(2, fake.executionsOf("M", "deep").size());
      assertEquals(1, result.counters().failedTasks());
      assertEquals(2, result.graph().stateCount());
    }

    @Test
    void shouldNotRetryWhenPlanDoesNotChange() {
      var fake = app().rejectEntry("home");

      var result = crawl(fake);

      assertEquals(1, fake.executionsOf("home", "open").size());
      assertEquals(1, result.counters().failedTasks());
    }
  }

  @Nested
  class Counters {

    @Test
    void shouldCountReloadsAvoided() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "a", "b")
              .page("A", "/a")
              .page("B", "/b")
              .link("home", "a", "A")
              .link("home", "b", "B");

      var result = crawl(fake);

      assertEquals(2, result.counters().executedTasks());
      assertEquals(1, result.counters().reloadsAvoided());
    }
  }

  @Nested
  class Limits {

    private FakeTaskExecutor chain() {
      return new FakeTaskExecutor()
          .page("home", "/home", "a")
          .page("A", "/a", "b")
          .page("B", "/b", "c")
          .page("C", "/c")
          .link("home", "a", "A")
          .link("A", "b", "B")
          .link("B", "c", "C");
    }

    @Test
    void shouldStopAtMaxDepth() {
      var result = crawl(chain(), limits(2, 50, 200));

      assertEquals(3, result.graph().stateCount());
      assertEquals(2, result.counters().executedTasks());
    }

    @Test
    void shouldStopAtMaxStates() {
      var result = crawl(fourStateApp(), limits(5, 2, 200));

      assertEquals(2, result.graph().stateCount());
      assertEquals(1, result.counters().executedTasks());
    }

    @Test
    void shouldStopAtMaxActions() {
      var result = crawl(fourStateApp(), limits(5, 50, 2));

      assertEquals(2, result.counters().executedTasks());
    }
  }

  @Nested
  class Resources {

    @Test
    void shouldCloseExecutorAfterCrawl() {
      var fake = fourStateApp();

      crawl(fake);

      assertTrue(fake.closed);
    }

    @Test
    void shouldCloseExecutorWhenOpenFails() {
      var failure = new IllegalStateException("boom");
      var fake = fourStateApp().failOpen(failure);

      var thrown = assertThrows(IllegalStateException.class, () -> crawl(fake));

      assertSame(failure, thrown);
      assertTrue(fake.closed);
    }
  }

  @Nested
  class Result {

    @Test
    void shouldReturnGraphWithRootOnlyWhenNothingToClick() {
      var fake = new FakeTaskExecutor().page("home", "/home");

      var result = crawl(fake);

      assertEquals(1, result.graph().stateCount());
      assertTrue(result.requests().isEmpty());
      assertTrue(fake.executions.isEmpty());
    }
  }
}
