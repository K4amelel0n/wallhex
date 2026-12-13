package wallhex.crawler.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.browser.ElementTarget;
import wallhex.crawler.config.CrawlingConfig;
import wallhex.crawler.form.FormTarget;
import wallhex.crawler.form.SubmitControl;
import wallhex.crawler.task.ClickTask;
import wallhex.crawler.task.CrawlTask;
import wallhex.crawler.task.SubmitTask;

class CrawlingPolicyTest {

  private static final int MAX_DEPTH = 3;
  private static final int MAX_STATES = 10;
  private static final Duration MAX_DURATION = Duration.ofMinutes(10);
  private static final String HOME = "https://example.com/home";

  private CrawlingPolicy policy;

  private static CrawlTask task(String expectedText, int depth) {
    return new ClickTask(HOME, new ElementTarget("#a", "a", expectedText), depth);
  }

  private static CrawlTask taskWithHref(String href) {
    return new ClickTask(HOME, new ElementTarget("#a", "a", "Go", href), 1);
  }

  private static SubmitTask submit(String action, String submitText, int depth) {
    SubmitControl control = submitText == null ? null : new SubmitControl("#go", submitText);
    var form = new FormTarget(action, "post", "", List.of(), "#f", control);
    return new SubmitTask(HOME, form, null, depth);
  }

  @BeforeEach
  void setUp() {
    policy =
        new CrawlingPolicy(
            new CrawlingConfig(
                MAX_DEPTH,
                MAX_STATES,
                MAX_DURATION,
                Set.of("example.com"),
                List.of("logout", "delete", "usuń", "sign out")));
  }

  @Nested
  class CanSchedule {

    @Test
    void shouldAcceptOrdinaryTask() {
      assertTrue(policy.canSchedule(task("Add to basket", 1)));
    }

    @Test
    void shouldAcceptDepthBelowLimit() {
      assertTrue(policy.canSchedule(task("Open", MAX_DEPTH - 1)));
    }

    @Test
    void shouldAcceptDepthEqualToLimit() {
      assertTrue(policy.canSchedule(task("Open", MAX_DEPTH)));
    }

    @Test
    void shouldRejectDepthAboveLimit() {
      assertFalse(policy.canSchedule(task("Open", MAX_DEPTH + 1)));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "logout",
          "Logout",
          "LOGOUT",
          "Delete account",
          "Usuń konto",
          "USUŃ",
          "Sign out",
          "Please SIGN OUT now"
        })
    void shouldRejectExcludedKeywordIgnoringCase(String text) {
      assertFalse(policy.canSchedule(task(text, 1)));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "https://example.com/next",
          "http://example.com:8080/next",
          "#section",
          "javascript:void(0)",
          "mailto:a@example.com"
        })
    void shouldAcceptHrefInScopeOrWithoutHost(String href) {
      assertTrue(policy.canSchedule(taskWithHref(href)));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "https://github.com/x",
          "http://accounts.google.com/login",
          "https://sub.example.com/"
        })
    void shouldRejectHrefOutsideAllowedHosts(String href) {
      assertFalse(policy.canSchedule(taskWithHref(href)));
    }

    @Test
    void shouldAcceptEmptyHref() {
      assertTrue(policy.canSchedule(taskWithHref("")));
    }

    @Test
    void shouldAcceptNullHref() {
      assertTrue(policy.canSchedule(taskWithHref(null)));
    }

    @Test
    void shouldAcceptEmptyExpectedText() {
      assertTrue(policy.canSchedule(task("", 1)));
    }
  }

  @Nested
  class CanScheduleSubmit {

    @Test
    void shouldAllowFormInScope() {
      assertTrue(policy.canSchedule(submit("https://example.com/search", "Search", 1)));
    }

    @Test
    void shouldAllowFormWithoutSubmitControl() {
      assertTrue(policy.canSchedule(submit("https://example.com/search", null, 1)));
    }

    @Test
    void shouldRejectDepthBeyondLimit() {
      assertFalse(
          policy.canSchedule(submit("https://example.com/search", "Search", MAX_DEPTH + 1)));
    }

    @Test
    void shouldRejectActionOutsideScope() {
      assertFalse(policy.canSchedule(submit("https://evil.com/search", "Search", 1)));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"Delete account", "LOGOUT", "Sign out"})
    void shouldRejectExcludedKeywordInSubmitText(String text) {
      assertFalse(policy.canSchedule(submit("https://example.com/search", text, 1)));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"https://example.com/logout", "https://example.com/api/Delete/7"})
    void shouldRejectExcludedKeywordInActionPath(String action) {
      assertFalse(policy.canSchedule(submit(action, "Send", 1)));
    }

    @Test
    void shouldIgnoreKeywordInQueryOfAction() {
      assertTrue(policy.canSchedule(submit("https://example.com/search?mode=delete", "Send", 1)));
    }
  }

  @Nested
  class IsInScope {

    @Test
    void shouldAcceptAllowedHost() {
      assertTrue(policy.isInScope("https://example.com/products"));
    }

    @Test
    void shouldAcceptAllowedHostOnAnotherPort() {
      assertTrue(policy.isInScope("https://example.com:8443/products"));
    }

    @Test
    void shouldRejectOtherHost() {
      assertFalse(policy.isInScope("https://evil.com/products"));
    }

    @Test
    void shouldRejectSubdomainOfAllowedHost() {
      assertFalse(policy.isInScope("https://api.example.com/products"));
    }

    @Test
    void shouldRejectHostThatOnlyContainsAllowedHost() {
      assertFalse(policy.isInScope("https://example.com.evil.com/"));
    }

    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = {"", "not a url", "example.com"})
    void shouldRejectMalformedUrl(String url) {
      assertFalse(policy.isInScope(url));
    }
  }

  @Nested
  class ShouldStop {

    @Test
    void shouldContinueBelowBothLimits() {
      assertFalse(policy.shouldStop(MAX_STATES - 1, MAX_DURATION.minusMillis(1)));
    }

    @Test
    void shouldStopWhenStatesReachLimit() {
      assertTrue(policy.shouldStop(MAX_STATES, Duration.ZERO));
    }

    @Test
    void shouldStopWhenStatesExceedLimit() {
      assertTrue(policy.shouldStop(MAX_STATES + 1, Duration.ZERO));
    }

    @Test
    void shouldStopWhenDurationReachesLimit() {
      assertTrue(policy.shouldStop(0, MAX_DURATION));
    }

    @Test
    void shouldStopWhenDurationExceedsLimit() {
      assertTrue(policy.shouldStop(0, MAX_DURATION.plusMillis(1)));
    }
  }

  @Nested
  class SkipReasonOf {

    @Test
    void shouldBeEmptyForAcceptedTask() {
      assertEquals(Optional.empty(), policy.skipReason(task("Open", 1)));
    }

    @Test
    void shouldReportDepth() {
      assertEquals(Optional.of(SkipReason.DEPTH), policy.skipReason(task("Open", MAX_DEPTH + 1)));
    }

    @Test
    void shouldReportOutOfScopeHref() {
      assertEquals(
          Optional.of(SkipReason.OUT_OF_SCOPE),
          policy.skipReason(taskWithHref("https://evil.com/x")));
    }

    @Test
    void shouldReportExcludedKeyword() {
      assertEquals(
          Optional.of(SkipReason.EXCLUDED_KEYWORD), policy.skipReason(task("Delete item", 1)));
    }

    @Test
    void shouldPreferDepthOverOtherReasons() {
      assertEquals(
          Optional.of(SkipReason.DEPTH), policy.skipReason(task("Delete item", MAX_DEPTH + 1)));
    }

    @Test
    void shouldReportOutOfScopeFormAction() {
      assertEquals(
          Optional.of(SkipReason.OUT_OF_SCOPE),
          policy.skipReason(submit("https://evil.com/search", "Search", 1)));
    }

    @Test
    void shouldReportExcludedKeywordInFormAction() {
      assertEquals(
          Optional.of(SkipReason.EXCLUDED_KEYWORD),
          policy.skipReason(submit("https://example.com/delete", "Send", 1)));
    }

    @Test
    void shouldAgreeWithCanSchedule() {
      CrawlTask skipped = task("Open", MAX_DEPTH + 1);

      assertEquals(policy.skipReason(skipped).isEmpty(), policy.canSchedule(skipped));
    }
  }
}
