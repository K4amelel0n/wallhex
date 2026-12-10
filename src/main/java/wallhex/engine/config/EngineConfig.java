package wallhex.engine.config;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public record EngineConfig(
    Path requestsFile,
    Path findingsFile,
    List<String> excludedPathKeywords,
    Set<String> excludedMethods) {

  public static final Path DEFAULT_FINDINGS_FILE = Path.of("wallhex-findings.json");
  public static final List<String> DEFAULT_EXCLUDED_PATH_KEYWORDS = List.of("logout");
  public static final Set<String> DEFAULT_EXCLUDED_METHODS = Set.of("DELETE");

  public EngineConfig {
    if (requestsFile != null && requestsFile.toString().isBlank()) {
      throw new IllegalArgumentException("requestsFile must not be blank");
    }
    Objects.requireNonNull(findingsFile, "findingsFile");
    if (findingsFile.toString().isBlank()) {
      throw new IllegalArgumentException("findingsFile must not be blank");
    }
    if (excludedPathKeywords == null) {
      throw new IllegalArgumentException("excludedPathKeywords must not be null");
    }
    if (excludedPathKeywords.stream().anyMatch(keyword -> keyword == null || keyword.isBlank())) {
      throw new IllegalArgumentException("excludedPathKeywords must not contain blank entries");
    }
    excludedPathKeywords = List.copyOf(excludedPathKeywords);
    if (excludedMethods == null) {
      throw new IllegalArgumentException("excludedMethods must not be null");
    }
    if (excludedMethods.stream().anyMatch(method -> method == null || method.isBlank())) {
      throw new IllegalArgumentException("excludedMethods must not contain blank entries");
    }
    excludedMethods = Set.copyOf(excludedMethods);
  }

  public static EngineConfig defaults() {
    return new EngineConfig(
        null, DEFAULT_FINDINGS_FILE, DEFAULT_EXCLUDED_PATH_KEYWORDS, DEFAULT_EXCLUDED_METHODS);
  }
}
