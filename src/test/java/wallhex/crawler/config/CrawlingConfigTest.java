package wallhex.crawler.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CrawlingConfigTest {

  private static final Set<String> HOSTS = Set.of("example.com");
  private static final List<String> KEYWORDS = List.of("logout", "delete");
  private static final Duration DURATION = Duration.ofMinutes(1);

  @Nested
  class Validation {

    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = {-1, -100})
    void shouldRejectNegativeMaxDepth(int value) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlingConfig(value, 10, DURATION, HOSTS, KEYWORDS));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(ints = {-1, -100})
    void shouldRejectNegativeMaxStates(int value) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlingConfig(3, value, DURATION, HOSTS, KEYWORDS));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("wallhex.crawler.config.CrawlingConfigTest#nonPositiveDurations")
    void shouldRejectNonPositiveMaxDuration(Duration value) {
      assertThrows(
          IllegalArgumentException.class, () -> new CrawlingConfig(3, 10, value, HOSTS, KEYWORDS));
    }

    @Test
    void shouldRejectNullMaxDuration() {
      assertThrows(
          IllegalArgumentException.class, () -> new CrawlingConfig(3, 10, null, HOSTS, KEYWORDS));
    }

    @Test
    void shouldAcceptZeroDepthAndStates() {
      assertDoesNotThrow(() -> new CrawlingConfig(0, 0, DURATION, HOSTS, KEYWORDS));
    }

    @Test
    void shouldRejectNullAllowedHosts() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlingConfig(3, 10, DURATION, null, KEYWORDS));
    }

    @Test
    void shouldRejectEmptyAllowedHosts() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlingConfig(3, 10, DURATION, Set.of(), KEYWORDS));
    }

    @Test
    void shouldRejectNullExcludedKeywords() {
      assertThrows(
          IllegalArgumentException.class, () -> new CrawlingConfig(3, 10, DURATION, HOSTS, null));
    }

    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = {"", "   "})
    void shouldRejectBlankKeyword(String keyword) {
      List<String> keywords = List.of("logout", keyword);

      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlingConfig(3, 10, DURATION, HOSTS, keywords));
    }

    @Test
    void shouldAcceptEmptyExcludedKeywords() {
      assertDoesNotThrow(() -> new CrawlingConfig(3, 10, DURATION, HOSTS, List.of()));
    }

    @Test
    void shouldCopyExcludedKeywordsDefensively() {
      List<String> keywords = new ArrayList<>(KEYWORDS);
      CrawlingConfig config = new CrawlingConfig(3, 10, DURATION, HOSTS, keywords);

      keywords.add("reset");

      assertEquals(KEYWORDS, config.excludedKeywords());
    }
  }

  @Nested
  class ForRoot {

    @Test
    void shouldAllowHostOfRootUrl() {
      CrawlingConfig config = CrawlingConfig.forRoot("https://example.com/app");

      assertTrue(config.allowedHosts().contains("example.com"));
    }

    @Test
    void shouldIgnorePortAndPathWhenReadingHost() {
      CrawlingConfig config = CrawlingConfig.forRoot("http://localhost:8080/app?x=1");

      assertEquals(Set.of("localhost"), config.allowedHosts());
    }

    @Test
    void shouldExcludeLogoutAndDeleteByDefault() {
      CrawlingConfig config = CrawlingConfig.forRoot("https://example.com");

      assertTrue(config.excludedKeywords().contains("logout"));
      assertTrue(config.excludedKeywords().contains("delete"));
    }

    @Test
    void shouldSetPositiveLimits() {
      CrawlingConfig config = CrawlingConfig.forRoot("https://example.com");

      assertTrue(config.maxDepth() > 0);
      assertTrue(config.maxStates() > 0);
    }

    @Test
    void shouldLimitDurationToTenMinutes() {
      CrawlingConfig config = CrawlingConfig.forRoot("https://example.com");

      assertEquals(Duration.ofMinutes(10), config.maxDuration());
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "not a url", "example.com"})
    void shouldRejectInvalidRootUrl(String rootUrl) {
      assertThrows(IllegalArgumentException.class, () -> CrawlingConfig.forRoot(rootUrl));
    }
  }

  static Stream<Duration> nonPositiveDurations() {
    return Stream.of(Duration.ZERO, Duration.ofMillis(-1));
  }
}
