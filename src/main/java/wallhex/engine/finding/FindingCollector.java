package wallhex.engine.finding;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class FindingCollector {

  private static final Comparator<Finding> ORDER =
      Comparator.comparing((Finding f) -> f.type().severity())
          .reversed()
          .thenComparing(Finding::type)
          .thenComparing(f -> f.location().toString());

  private final ConcurrentMap<Key, Finding> findings = new ConcurrentHashMap<>();

  public void report(Finding finding) {
    findings.merge(
        new Key(finding.type(), finding.location()),
        finding,
        (kept, incoming) -> incoming.confidence() > kept.confidence() ? incoming : kept);
  }

  public List<Finding> findings() {
    return findings.values().stream().sorted(ORDER).toList();
  }

  private record Key(VulnType type, FindingLocation location) {}
}
