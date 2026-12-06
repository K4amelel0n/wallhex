package wallhex.evaluation;

import java.util.HashSet;
import java.util.Set;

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
