package wallhex.evaluation;

import java.util.HashSet;
import java.util.Set;

public record SurfaceComparison(
    Set<Endpoint> commonEndpoints,
    Set<Endpoint> onlyFirstEndpoints,
    Set<Endpoint> onlySecondEndpoints,
    Set<Endpoint> commonStaticEndpoints,
    Set<Endpoint> onlyFirstStaticEndpoints,
    Set<Endpoint> onlySecondStaticEndpoints,
    Set<Endpoint> excludedFirstEndpoints,
    Set<Endpoint> excludedSecondEndpoints) {

  public SurfaceComparison {
    commonEndpoints = Set.copyOf(commonEndpoints);
    onlyFirstEndpoints = Set.copyOf(onlyFirstEndpoints);
    onlySecondEndpoints = Set.copyOf(onlySecondEndpoints);
    commonStaticEndpoints = Set.copyOf(commonStaticEndpoints);
    onlyFirstStaticEndpoints = Set.copyOf(onlyFirstStaticEndpoints);
    onlySecondStaticEndpoints = Set.copyOf(onlySecondStaticEndpoints);
    excludedFirstEndpoints = Set.copyOf(excludedFirstEndpoints);
    excludedSecondEndpoints = Set.copyOf(excludedSecondEndpoints);
  }

  public static SurfaceComparison of(AttackSurface first, AttackSurface second) {
    return new SurfaceComparison(
        intersection(first.endpoints(), second.endpoints()),
        difference(first.endpoints(), second.endpoints()),
        difference(second.endpoints(), first.endpoints()),
        intersection(first.staticEndpoints(), second.staticEndpoints()),
        difference(first.staticEndpoints(), second.staticEndpoints()),
        difference(second.staticEndpoints(), first.staticEndpoints()),
        first.excludedEndpoints(),
        second.excludedEndpoints());
  }

  public String summary(String firstName, String secondName) {
    return """
        %-12s %10s %10s %10s
        %-12s %10d %10d %10d
        %-12s %10d %10d %10d
        excluded (no response): %s %d, %s %d
        """
        .formatted(
            "",
            "common",
            "only " + firstName,
            "only " + secondName,
            "dynamic",
            commonEndpoints.size(),
            onlyFirstEndpoints.size(),
            onlySecondEndpoints.size(),
            "static",
            commonStaticEndpoints.size(),
            onlyFirstStaticEndpoints.size(),
            onlySecondStaticEndpoints.size(),
            firstName,
            excludedFirstEndpoints.size(),
            secondName,
            excludedSecondEndpoints.size());
  }

  public String report(String firstName, String secondName) {
    StringBuilder report = new StringBuilder();
    report.append(summary(firstName, secondName)).append('\n');
    appendSection(report, "ENDPOINTS common", commonEndpoints);
    appendSection(report, "ENDPOINTS only " + firstName, onlyFirstEndpoints);
    appendSection(report, "ENDPOINTS only " + secondName, onlySecondEndpoints);
    appendSection(report, "STATIC ENDPOINTS common", commonStaticEndpoints);
    appendSection(report, "STATIC ENDPOINTS only " + firstName, onlyFirstStaticEndpoints);
    appendSection(report, "STATIC ENDPOINTS only " + secondName, onlySecondStaticEndpoints);
    appendSection(report, "EXCLUDED " + firstName + " (no response)", excludedFirstEndpoints);
    appendSection(report, "EXCLUDED " + secondName + " (no response)", excludedSecondEndpoints);
    return report.toString();
  }

  private static void appendSection(StringBuilder report, String title, Set<Endpoint> endpoints) {
    report.append("== ").append(title).append(" (").append(endpoints.size()).append(") ==\n");
    endpoints.stream()
        .map(endpoint -> endpoint.method() + " " + endpoint.path())
        .sorted()
        .forEach(line -> report.append(line).append('\n'));
    report.append('\n');
  }

  private static <T> Set<T> intersection(Set<T> a, Set<T> b) {
    Set<T> result = new HashSet<>(a);
    result.retainAll(b);
    return result;
  }

  private static <T> Set<T> difference(Set<T> a, Set<T> b) {
    Set<T> result = new HashSet<>(a);
    result.removeAll(b);
    return result;
  }
}
