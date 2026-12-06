package wallhex.evaluation;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

public record SurfaceComparison(
    Set<AttackVector> commonVectors,
    Set<AttackVector> onlyFirstVectors,
    Set<AttackVector> onlySecondVectors,
    Set<Endpoint> commonEndpoints,
    Set<Endpoint> onlyFirstEndpoints,
    Set<Endpoint> onlySecondEndpoints) {

  public SurfaceComparison {
    commonVectors = Set.copyOf(commonVectors);
    onlyFirstVectors = Set.copyOf(onlyFirstVectors);
    onlySecondVectors = Set.copyOf(onlySecondVectors);
    commonEndpoints = Set.copyOf(commonEndpoints);
    onlyFirstEndpoints = Set.copyOf(onlyFirstEndpoints);
    onlySecondEndpoints = Set.copyOf(onlySecondEndpoints);
  }

  public static SurfaceComparison of(AttackSurface first, AttackSurface second) {
    return new SurfaceComparison(
        intersection(first.vectors(), second.vectors()),
        difference(first.vectors(), second.vectors()),
        difference(second.vectors(), first.vectors()),
        intersection(first.endpoints(), second.endpoints()),
        difference(first.endpoints(), second.endpoints()),
        difference(second.endpoints(), first.endpoints()));
  }

  public String summary(String firstName, String secondName) {
    return """
        %-12s %10s %10s %10s
        %-12s %10d %10d %10d
        %-12s %10d %10d %10d
        """
        .formatted(
            "",
            "common",
            "only " + firstName,
            "only " + secondName,
            "vectors",
            commonVectors.size(),
            onlyFirstVectors.size(),
            onlySecondVectors.size(),
            "endpoints",
            commonEndpoints.size(),
            onlyFirstEndpoints.size(),
            onlySecondEndpoints.size());
  }

  public String report(String firstName, String secondName) {
    StringBuilder report = new StringBuilder();
    report.append(summary(firstName, secondName)).append('\n');
    appendSection(report, "VECTORS common", commonVectors, SurfaceComparison::describe);
    appendSection(
        report, "VECTORS only " + firstName, onlyFirstVectors, SurfaceComparison::describe);
    appendSection(
        report, "VECTORS only " + secondName, onlySecondVectors, SurfaceComparison::describe);
    appendSection(report, "ENDPOINTS common", commonEndpoints, SurfaceComparison::describe);
    appendSection(
        report, "ENDPOINTS only " + firstName, onlyFirstEndpoints, SurfaceComparison::describe);
    appendSection(
        report, "ENDPOINTS only " + secondName, onlySecondEndpoints, SurfaceComparison::describe);
    return report.toString();
  }

  private static <T> void appendSection(
      StringBuilder report, String title, Set<T> items, Function<T, String> describe) {
    report.append("== ").append(title).append(" (").append(items.size()).append(") ==\n");
    items.stream().map(describe).sorted().forEach(line -> report.append(line).append('\n'));
    report.append('\n');
  }

  private static String describe(AttackVector vector) {
    return "%s %s %s %s"
        .formatted(
            vector.endpoint().method(), vector.endpoint().path(), vector.location(), vector.name());
  }

  private static String describe(Endpoint endpoint) {
    return endpoint.method() + " " + endpoint.path();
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
