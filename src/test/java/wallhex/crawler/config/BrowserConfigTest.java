package wallhex.crawler.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

public class BrowserConfigTest {

  private static final List<String> SELECTORS = List.of("button");
  private static final Duration TIMEOUT = Duration.ofSeconds(1);
  private static final Duration CAP = Duration.ofSeconds(2);
  private static final Set<String> HOSTS = Set.of("app.test");
  private static final List<String> OVERLAYS = List.of(".banner .close");

  @Nested
  class Constructor {

    @ParameterizedTest(name = "{0}")
    @NullAndEmptySource
    void shouldRejectMissingSelectors(List<String> selectors) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new BrowserConfig(selectors, TIMEOUT, CAP, HOSTS, OVERLAYS));
    }

    @Test
    void shouldKeepSelectorsInOrder() {
      BrowserConfig config =
          new BrowserConfig(List.of("button", "a[href]"), TIMEOUT, CAP, HOSTS, OVERLAYS);

      assertEquals(List.of("button", "a[href]"), config.clickableSelectors());
    }

    @Test
    void shouldCopyInputList() {
      List<String> source = new ArrayList<>(List.of("button"));

      BrowserConfig config = new BrowserConfig(source, TIMEOUT, CAP, HOSTS, OVERLAYS);
      source.add("a[href]");

      assertEquals(List.of("button"), config.clickableSelectors());
    }

    @Test
    void shouldExposeImmutableList() {
      BrowserConfig config = new BrowserConfig(List.of("button"), TIMEOUT, CAP, HOSTS, OVERLAYS);

      assertThrows(
          UnsupportedOperationException.class, () -> config.clickableSelectors().add("a[href]"));
    }

    @ParameterizedTest(name = "{0}")
    @NullSource
    @MethodSource("wallhex.crawler.config.BrowserConfigTest#nonPositiveTimeouts")
    void shouldRejectNonPositiveClickTimeout(Duration timeout) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new BrowserConfig(SELECTORS, timeout, CAP, HOSTS, OVERLAYS));
    }

    @ParameterizedTest(name = "{0}")
    @NullSource
    @MethodSource("wallhex.crawler.config.BrowserConfigTest#nonPositiveTimeouts")
    void shouldRejectNonPositiveNetworkWaitCap(Duration cap) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new BrowserConfig(SELECTORS, TIMEOUT, cap, HOSTS, OVERLAYS));
    }

    @Test
    void shouldRejectNullOverlayDismissSelectors() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new BrowserConfig(SELECTORS, TIMEOUT, CAP, HOSTS, null));
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"", "   "})
    void shouldRejectBlankOverlayDismissSelector(String selector) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new BrowserConfig(SELECTORS, TIMEOUT, CAP, HOSTS, List.of(selector)));
    }

    @Test
    void shouldAcceptEmptyOverlayDismissSelectors() {
      BrowserConfig config = new BrowserConfig(SELECTORS, TIMEOUT, CAP, HOSTS, List.of());

      assertEquals(List.of(), config.overlayDismissSelectors());
    }
  }

  @Nested
  class WithClickableSelectors {

    @Test
    void shouldReplaceOnlySelectors() {
      BrowserConfig config = new BrowserConfig(SELECTORS, TIMEOUT, CAP, HOSTS, OVERLAYS);

      BrowserConfig changed = config.withClickableSelectors(List.of("a[href]"));

      assertEquals(new BrowserConfig(List.of("a[href]"), TIMEOUT, CAP, HOSTS, OVERLAYS), changed);
      assertEquals(SELECTORS, config.clickableSelectors());
    }

    @Test
    void shouldValidateNewSelectors() {
      BrowserConfig config = BrowserConfig.defaults();

      assertThrows(IllegalArgumentException.class, () -> config.withClickableSelectors(List.of()));
    }
  }

  @Nested
  class WithClickTimeout {

    @Test
    void shouldReplaceOnlyClickTimeout() {
      BrowserConfig config = new BrowserConfig(SELECTORS, TIMEOUT, CAP, HOSTS, OVERLAYS);

      BrowserConfig changed = config.withClickTimeout(Duration.ofMillis(200));

      assertEquals(
          new BrowserConfig(SELECTORS, Duration.ofMillis(200), CAP, HOSTS, OVERLAYS), changed);
      assertEquals(TIMEOUT, config.clickTimeout());
    }

    @Test
    void shouldValidateNewClickTimeout() {
      BrowserConfig config = BrowserConfig.defaults();

      assertThrows(IllegalArgumentException.class, () -> config.withClickTimeout(Duration.ZERO));
    }
  }

  @Nested
  class Defaults {

    @Test
    void shouldContainButtonLinkAndInputSelectors() {
      assertEquals(
          List.of("button", "a[href]", "input[type=\"submit\"]", "input[type=\"button\"]"),
          BrowserConfig.defaults().clickableSelectors());
    }

    @Test
    void shouldUseTwoSecondClickTimeout() {
      assertEquals(Duration.ofSeconds(2), BrowserConfig.defaults().clickTimeout());
    }

    @Test
    void shouldDismissJuiceShopCookieBanner() {
      assertEquals(
          List.of(".cc-window .cc-dismiss", ".cc-window .cc-btn"),
          BrowserConfig.defaults().overlayDismissSelectors());
    }
  }

  static Stream<Duration> nonPositiveTimeouts() {
    return Stream.of(Duration.ZERO, Duration.ofMillis(-1));
  }

  @Nested
  class WithNetworkWaitCap {

    @Test
    void shouldReplaceOnlyNetworkWaitCap() {
      BrowserConfig config = new BrowserConfig(SELECTORS, TIMEOUT, CAP, HOSTS, OVERLAYS);

      BrowserConfig changed = config.withNetworkWaitCap(Duration.ofMillis(300));

      assertEquals(
          new BrowserConfig(SELECTORS, TIMEOUT, Duration.ofMillis(300), HOSTS, OVERLAYS), changed);
      assertEquals(CAP, config.networkWaitCap());
    }
  }

  @Nested
  class WithWaitHosts {

    @Test
    void shouldReplaceOnlyWaitHosts() {
      BrowserConfig config = new BrowserConfig(SELECTORS, TIMEOUT, CAP, HOSTS, OVERLAYS);

      BrowserConfig changed = config.withWaitHosts(Set.of("other.test"));

      assertEquals(
          new BrowserConfig(SELECTORS, TIMEOUT, CAP, Set.of("other.test"), OVERLAYS), changed);
      assertEquals(HOSTS, config.waitHosts());
    }

    @Test
    void shouldRejectNullWaitHosts() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new BrowserConfig(SELECTORS, TIMEOUT, CAP, null, OVERLAYS));
    }
  }

  @Nested
  class WithOverlayDismissSelectors {

    @Test
    void shouldReplaceOnlyOverlayDismissSelectors() {
      BrowserConfig config = new BrowserConfig(SELECTORS, TIMEOUT, CAP, HOSTS, OVERLAYS);

      BrowserConfig changed = config.withOverlayDismissSelectors(List.of(".popup .ok"));

      assertEquals(
          new BrowserConfig(SELECTORS, TIMEOUT, CAP, HOSTS, List.of(".popup .ok")), changed);
      assertEquals(OVERLAYS, config.overlayDismissSelectors());
    }
  }
}
