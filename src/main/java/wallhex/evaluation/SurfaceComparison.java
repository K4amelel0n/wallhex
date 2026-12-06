package wallhex.evaluation;

import java.util.HashSet;
import java.util.Set;

public record SurfaceComparison(
    Set<Endpoint> commonEndpoints,
    Set<Endpoint> onlyFirstEndpoints,
    Set<Endpoint> onlySecondEndpoints) {

  public SurfaceComparison {
    commonEndpoints = Set.copyOf(commonEndpoints);
    onlyFirstEndpoints = Set.copyOf(onlyFirstEndpoints);
    onlySecondEndpoints = Set.copyOf(onlySecondEndpoints);
  }

  public static SurfaceComparison of(AttackSurface first, AttackSurface second) {
    return new SurfaceComparison(
        intersection(first.endpoints(), second.endpoints()),
        difference(first.endpoints(), second.endpoints()),
        difference(second.endpoints(), first.endpoints()));
  }

  public String summary(String firstName, String secondName) {
    return """
        %-12s %10s %10s %10s
        %-12s %10d %10d %10d
        """
        .formatted(
            "",
            "common",
            "only " + firstName,
            "only " + secondName,
            "endpoints",
            commonEndpoints.size(),
            onlyFirstEndpoints.size(),
            onlySecondEndpoints.size());
  }

  public String report(String firstName, String secondName) {
    StringBuilder report = new StringBuilder();
    report.append(summary(firstName, secondName)).append('\n');
    appendSection(report, "ENDPOINTS common", commonEndpoints);
    appendSection(report, "ENDPOINTS only " + firstName, onlyFirstEndpoints);
    appendSection(report, "ENDPOINTS only " + secondName, onlySecondEndpoints);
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
