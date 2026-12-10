package wallhex.crawler.config;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public record CrawlingConfig(
    int maxDepth,
    int maxStates,
    Duration maxDuration,
    Set<String> allowedHosts,
    List<String> excludedKeywords) {

  public static final int DEFAULT_MAX_DEPTH = 5;
  public static final int DEFAULT_MAX_STATES = 200;
  public static final Duration DEFAULT_MAX_DURATION = Duration.ofMinutes(10);
  public static final List<String> DEFAULT_EXCLUDED_KEYWORDS =
      List.of("logout", "sign out", "delete", "remove", "wyloguj", "usuń");

  public CrawlingConfig {
    if (maxDepth < 0) {
      throw new IllegalArgumentException("maxDepth must not be negative");
    }
    if (maxStates < 0) {
      throw new IllegalArgumentException("maxStates must not be negative");
    }
    if (maxDuration == null || maxDuration.isNegative() || maxDuration.isZero()) {
      throw new IllegalArgumentException("maxDuration must be positive");
    }
    if (allowedHosts == null || allowedHosts.isEmpty()) {
      throw new IllegalArgumentException("allowedHosts must not be empty");
    }
    allowedHosts = Set.copyOf(allowedHosts);

    if (excludedKeywords == null) {
      throw new IllegalArgumentException("excludedKeywords must not be null");
    }
    if (excludedKeywords.stream().anyMatch(keyword -> keyword == null || keyword.isBlank())) {
      throw new IllegalArgumentException("excludedKeywords must not contain blank entries");
    }
    excludedKeywords =
        excludedKeywords.stream().map(keyword -> keyword.toLowerCase(Locale.ROOT)).toList();
  }

  public static CrawlingConfig forRoot(String rootUrl) {
    return new CrawlingConfig(
        DEFAULT_MAX_DEPTH,
        DEFAULT_MAX_STATES,
        DEFAULT_MAX_DURATION,
        Set.of(hostOf(rootUrl)),
        DEFAULT_EXCLUDED_KEYWORDS);
  }

  public static String hostOf(String rootUrl) {
    if (rootUrl == null || rootUrl.isBlank()) {
      throw new IllegalArgumentException("rootUrl must not be blank");
    }
    String host = URI.create(rootUrl).getHost();
    if (host == null) {
      throw new IllegalArgumentException("rootUrl has no host: " + rootUrl);
    }
    return host.toLowerCase(Locale.ROOT);
  }
}
