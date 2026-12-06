package wallhex.crawler.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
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
    void shouldDiscoverFourPages() {
      var result = crawl(fourStateApp());

      assertEquals(4, result.graph().pageCount());
      assertEquals(3, result.counters().executedTasks());
      assertEquals(0, result.counters().failedTasks());
    }

    @Test
    void shouldRegisterEveryObservedComponent() {
      var result = crawl(fourStateApp());

      assertEquals(3, result.graph().componentCount());
    }

    @Test
    void shouldNotScheduleTasksOfKnownPageAgain() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "a")
              .page("A", "/a", "back")
              .link("home", "a", "A")
              .link("A", "back", "home");

      var result = crawl(fake);

      assertEquals(2, result.graph().pageCount());
      assertEquals(2, result.counters().executedTasks());
      assertEquals(1, fake.executionsOf("home", "a").size());
      assertEquals(1, fake.executionsOf("A", "back").size());
    }

    @Test
    void shouldHandleButtonThatKeepsThePage() {
      var fake = new FakeTaskExecutor().page("home", "/home", "noop");

      var result = crawl(fake);

      assertEquals(1, result.graph().pageCount());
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
    void shouldNotExploreOutOfScopePages() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "a")
              .page("other", "https://other.com/x", "x")
              .page("next", "https://other.com/y")
              .link("home", "a", "other")
              .link("other", "x", "next");

      var result = crawl(fake);

      assertEquals(1, result.graph().pageCount());
      assertFalse(result.graph().hasPage(fake.url("other")));
      assertEquals(1, result.counters().executedTasks());
      assertTrue(fake.executionsOf("other", "x").isEmpty());
    }

    @Test
    void shouldNotClickLinkToExternalHost() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "ext", "a")
              .page("other", "https://other.com/x")
              .page("A", "/a")
              .href("home", "ext", "https://other.com/x")
              .link("home", "ext", "other")
              .link("home", "a", "A");

      var result = crawl(fake);

      assertTrue(fake.executionsOf("home", "ext").isEmpty());
      assertEquals(1, fake.executionsOf("home", "a").size());
      assertFalse(result.graph().hasPage(fake.url("other")));
      assertEquals(2, result.graph().pageCount());
    }

    @Test
    void shouldContinueWithNextTaskAfterClickLeavesScope() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "login", "a")
              .page("idp", "https://accounts.other.com/login", "go")
              .page("A", "/a")
              .link("home", "login", "idp")
              .link("idp", "go", "A")
              .link("home", "a", "A");

      var result = crawl(fake);

      assertTrue(fake.executionsOf("idp", "go").isEmpty());
      assertEquals(1, fake.executionsOf("home", "a").size());
      assertEquals(0, result.counters().failedTasks());
      assertEquals(2, result.counters().executedTasks());
      assertFalse(result.graph().hasPage(fake.url("idp")));
      assertTrue(result.graph().hasPage(fake.url("A")));
    }

    @Test
    void shouldRecordNavigationAsReplayStartOfTheNewPage() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "a")
              .page("A", "/a", "deep")
              .link("home", "a", "A");

      crawl(fake);

      var deep = fake.executionsOf("A", "deep").get(0);
      assertEquals(fake.url("A"), deep.path().startUrl());
      assertTrue(deep.path().actions().isEmpty());
    }
  }

  @Nested
  class RevealedComponents {

    private FakeTaskExecutor menuApp() {
      return new FakeTaskExecutor()
          .page("home", "/home", "menu")
          .reveal("home", "menu", "settings")
          .reveal("home", "settings", "advanced");
    }

    @Test
    void shouldScheduleRevealedComponents() {
      var fake = menuApp();

      var result = crawl(fake);

      assertEquals(3, result.counters().executedTasks());
      assertEquals(1, fake.executionsOf("home", "settings").size());
    }

    @Test
    void shouldReplayCausalChainForRevealedComponent() {
      var fake = menuApp();

      crawl(fake);

      var advanced = fake.executionsOf("home", "advanced").get(0);
      assertEquals(
          List.of("menu", "settings"),
          advanced.path().actions().stream().map(action -> action.identityKey()).toList());
    }

    @Test
    void shouldGiveRevealedComponentsDepthOfCausePlusOne() {
      var fake = menuApp();

      crawl(fake);

      assertEquals(2, fake.executionsOf("home", "settings").get(0).task().depth());
      assertEquals(3, fake.executionsOf("home", "advanced").get(0).task().depth());
    }

    @Test
    void shouldRespectMaxDepthForRevealedComponents() {
      var result = crawl(menuApp(), limits(2, 50, 200));

      assertEquals(2, result.counters().executedTasks());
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
    void shouldDropRequestsToHostsOutsideScope() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home", "load")
              .link("home", "load", "home")
              .request("home", "load", "/api/items")
              .request("home", "load", "https://tracker.other.com/collect");

      var result = crawl(fake);

      assertEquals(1, result.requests().size());
      assertEquals("https://example.com/api/items", result.requests().get(0).request().url());
    }

    @Test
    void shouldDropFirstLoadRequestsToHostsOutsideScope() {
      var fake =
          new FakeTaskExecutor()
              .page("home", "/home")
              .loadRequest("home", "/api/items")
              .loadRequest("home", "https://tracker.other.com/collect");

      var result = crawl(fake);

      assertEquals(1, result.pageRequests().size());
      assertEquals("https://example.com/api/items", result.pageRequests().get(0).request().url());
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
      assertEquals(3, result.graph().pageCount());
    }

    @Test
    void shouldNotRetryAnyErrorKind() {
      var fake = fourStateApp().fail("home", "a", ErrorKind.PREREQUISITE_FAILED);

      crawl(fake);

      assertEquals(1, fake.executionsOf("home", "a").size());
    }
  }

  @Nested
  class PageRequests {

    private FakeTaskExecutor reloadingApp() {
      return new FakeTaskExecutor()
          .page("home", "/home", "toAbout")
          .page("about", "/about", "bad", "good", "bad2", "good2")
          .link("home", "toAbout", "about")
          .fail("about", "bad", ErrorKind.CLICK_TIMEOUT)
          .fail("about", "bad2", ErrorKind.CLICK_TIMEOUT)
          .loadRequest("home", "/api/boot")
          .loadRequest("about", "/api/about");
    }

    @Test
    void shouldKeepRequestsOfTheFirstLoadOfEachPage() {
      var result = crawl(reloadingApp());

      assertEquals(
          List.of("https://example.com/api/boot", "https://example.com/api/about"),
          result.pageRequests().stream().map(entry -> entry.request().url()).toList());
    }

    @Test
    void shouldIgnoreRequestsOfLaterLoadsOfTheSamePage() {
      var fake = reloadingApp();

      var result = crawl(fake);

      assertEquals(
          1,
          result.pageRequests().stream()
              .filter(entry -> entry.request().url().endsWith("/api/about"))
              .count());
    }

    @Test
    void shouldRecordThePageUrlOfEachRequest() {
      var fake = reloadingApp();

      var result = crawl(fake);

      assertEquals(
          List.of(fake.url("home"), fake.url("about")),
          result.pageRequests().stream().map(entry -> entry.pageUrl()).toList());
    }
  }

  @Nested
  class MissingOutcome {

    @Test
    void shouldCountTaskAsFailedWhenExecutorEmitsNothing() {
      var fake = fourStateApp().silent();

      var result = crawl(fake);

      assertEquals(3, result.counters().executedTasks());
      assertEquals(3, result.counters().failedTasks());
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

      assertEquals(3, result.graph().pageCount());
      assertEquals(2, result.counters().executedTasks());
    }

    @Test
    void shouldStopAtMaxStates() {
      var result = crawl(fourStateApp(), limits(5, 2, 200));

      assertEquals(2, result.graph().pageCount());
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

      assertEquals(1, result.graph().pageCount());
      assertTrue(result.requests().isEmpty());
      assertTrue(fake.executions.isEmpty());
    }
  }
}
