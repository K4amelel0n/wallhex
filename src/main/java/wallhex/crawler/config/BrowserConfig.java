package wallhex.crawler.config;

import java.time.Duration;
import java.util.List;
import java.util.Set;

public record BrowserConfig(
    List<String> clickableSelectors,
    Duration clickTimeout,
    Duration networkWaitCap,
    Set<String> waitHosts,
    List<String> overlayDismissSelectors) {

  public BrowserConfig {
    if (clickableSelectors == null || clickableSelectors.isEmpty()) {
      throw new IllegalArgumentException("clickableSelectors must not be empty");
    }
    clickableSelectors = List.copyOf(clickableSelectors);

    if (clickTimeout == null || clickTimeout.isZero() || clickTimeout.isNegative()) {
      throw new IllegalArgumentException("clickTimeout must be positive");
    }

    if (networkWaitCap == null || networkWaitCap.isZero() || networkWaitCap.isNegative()) {
      throw new IllegalArgumentException("networkWaitCap must be positive");
    }

    if (waitHosts == null) {
      throw new IllegalArgumentException("waitHosts must not be null");
    }
    waitHosts = Set.copyOf(waitHosts);

    if (overlayDismissSelectors == null) {
      throw new IllegalArgumentException("overlayDismissSelectors must not be null");
    }
    if (overlayDismissSelectors.stream().anyMatch(s -> s == null || s.isBlank())) {
      throw new IllegalArgumentException("overlayDismissSelectors must not contain blank entries");
    }
    overlayDismissSelectors = List.copyOf(overlayDismissSelectors);
  }

  public static BrowserConfig defaults() {
    return new BrowserConfig(
        List.of("button", "a[href]", "input[type=\"submit\"]", "input[type=\"button\"]"),
        Duration.ofSeconds(2),
        Duration.ofSeconds(1),
        Set.of(),
        List.of(".cc-window .cc-dismiss", ".cc-window .cc-btn"));
  }

  public BrowserConfig withClickableSelectors(List<String> newClickableSelectors) {
    return new BrowserConfig(
        newClickableSelectors, clickTimeout, networkWaitCap, waitHosts, overlayDismissSelectors);
  }

  public BrowserConfig withClickTimeout(Duration newClickTimeout) {
    return new BrowserConfig(
        clickableSelectors, newClickTimeout, networkWaitCap, waitHosts, overlayDismissSelectors);
  }

  public BrowserConfig withNetworkWaitCap(Duration newNetworkWaitCap) {
    return new BrowserConfig(
        clickableSelectors, clickTimeout, newNetworkWaitCap, waitHosts, overlayDismissSelectors);
  }

  public BrowserConfig withWaitHosts(Set<String> newWaitHosts) {
    return new BrowserConfig(
        clickableSelectors, clickTimeout, networkWaitCap, newWaitHosts, overlayDismissSelectors);
  }

  public BrowserConfig withOverlayDismissSelectors(List<String> newOverlayDismissSelectors) {
    return new BrowserConfig(
        clickableSelectors, clickTimeout, networkWaitCap, waitHosts, newOverlayDismissSelectors);
  }
}
