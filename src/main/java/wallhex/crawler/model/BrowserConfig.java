package wallhex.crawler.model;

import java.time.Duration;
import java.util.List;
import java.util.Set;

public record BrowserConfig(
    List<String> clickableSelectors,
    List<String> requestResourceTypes,
    Duration clickTimeout,
    Duration networkWaitCap,
    Set<String> waitHosts) {

  public BrowserConfig {
    if (clickableSelectors == null || clickableSelectors.isEmpty()) {
      throw new IllegalArgumentException("clickableSelectors must not be empty");
    }
    clickableSelectors = List.copyOf(clickableSelectors);

    if (requestResourceTypes == null) {
      throw new IllegalArgumentException("requestResourceTypes must not be null");
    }
    requestResourceTypes = List.copyOf(requestResourceTypes);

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
  }

  public static BrowserConfig defaults() {
    return new BrowserConfig(
        List.of("button", "a[href]", "input[type=\"submit\"]", "input[type=\"button\"]"),
        List.of("fetch", "xhr", "document"),
        Duration.ofMillis(1000),
        Duration.ofMillis(1000),
        Set.of());
  }

  public BrowserConfig withClickableSelectors(List<String> newClickableSelectors) {
    return new BrowserConfig(
        newClickableSelectors, requestResourceTypes, clickTimeout, networkWaitCap, waitHosts);
  }

  public BrowserConfig withClickTimeout(Duration newClickTimeout) {
    return new BrowserConfig(
        clickableSelectors, requestResourceTypes, newClickTimeout, networkWaitCap, waitHosts);
  }

  public BrowserConfig withNetworkWaitCap(Duration newNetworkWaitCap) {
    return new BrowserConfig(
        clickableSelectors, requestResourceTypes, clickTimeout, newNetworkWaitCap, waitHosts);
  }

  public BrowserConfig withWaitHosts(Set<String> newWaitHosts) {
    return new BrowserConfig(
        clickableSelectors, requestResourceTypes, clickTimeout, networkWaitCap, newWaitHosts);
  }
}
