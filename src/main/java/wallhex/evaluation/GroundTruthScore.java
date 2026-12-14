package wallhex.evaluation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

public record GroundTruthScore(
    String scheme,
    Map<GroundTruthEntry, Outcome> outcomes,
    List<ReportedFinding> notInManifest,
    List<GroundTruthEntry> skipped) {

  private static final String TOTAL = "TOTAL";

  public GroundTruthScore {
    outcomes = Collections.unmodifiableMap(new LinkedHashMap<>(outcomes));
    notInManifest = List.copyOf(notInManifest);
    skipped = List.copyOf(skipped);
  }

  public static GroundTruthScore of(
      GroundTruth truth, List<ReportedFinding> findings, String scheme) {
    Set<MatchKey> reported = findings.stream().map(MatchKey::of).collect(Collectors.toSet());
    Set<MatchKey> known = truth.entries().stream().map(MatchKey::of).collect(Collectors.toSet());

    Map<GroundTruthEntry, Outcome> outcomes = new LinkedHashMap<>();
    List<GroundTruthEntry> skipped = new ArrayList<>();
    for (GroundTruthEntry entry : truth.entries()) {
      if (!entry.appliesTo(scheme)) {
        skipped.add(entry);
        continue;
      }
      outcomes.put(entry, Outcome.of(entry.vulnerable(), reported.contains(MatchKey.of(entry))));
    }

    List<ReportedFinding> notInManifest =
        findings.stream().filter(finding -> !known.contains(MatchKey.of(finding))).toList();
    return new GroundTruthScore(scheme, outcomes, notInManifest, skipped);
  }

  public List<Metrics> metricsByType() {
    Set<String> types = new TreeSet<>();
    outcomes.keySet().forEach(entry -> types.add(entry.vulnType()));
    notInManifest.forEach(finding -> types.add(finding.type()));
    return types.stream().map(this::metricsOf).toList();
  }

  private Metrics metricsOf(String type) {
    return new Metrics(
        type,
        count(type, Outcome.TRUE_POSITIVE),
        count(type, Outcome.FALSE_POSITIVE) + notInManifestOf(type),
        count(type, Outcome.FALSE_NEGATIVE),
        count(type, Outcome.TRUE_NEGATIVE));
  }

  private int count(String type, Outcome outcome) {
    return (int)
        outcomes.entrySet().stream()
            .filter(e -> e.getKey().vulnType().equals(type) && e.getValue() == outcome)
            .count();
  }

  private int notInManifestOf(String type) {
    return (int) notInManifest.stream().filter(finding -> finding.type().equals(type)).count();
  }

  public Metrics total() {
    return metricsByType().stream()
        .reduce(new Metrics(TOTAL, 0, 0, 0, 0), (sum, metrics) -> sum.plus(metrics, TOTAL));
  }

  public List<GroundTruthEntry> entriesWith(Outcome outcome) {
    return outcomes.entrySet().stream()
        .filter(e -> e.getValue() == outcome)
        .map(Map.Entry::getKey)
        .toList();
  }

  public String report() {
    StringBuilder report = new StringBuilder();
    report.append("Scanned scheme: ").append(scheme).append("\n\n");
    report.append(row("type", "TP", "FP", "FN", "TN", "precision", "recall"));
    metricsByType().forEach(metrics -> report.append(row(metrics)));
    report.append(row(total()));
    report.append(
        section(
            "False negatives", entriesWith(Outcome.FALSE_NEGATIVE), GroundTruthEntry::describe));
    report.append(
        section(
            "False positives (in manifest)",
            entriesWith(Outcome.FALSE_POSITIVE),
            GroundTruthEntry::describe));
    report.append(
        section("False positives (not in manifest)", notInManifest, ReportedFinding::describe));
    report.append(
        section("Skipped (scheme is not " + scheme + ")", skipped, GroundTruthEntry::describe));
    return report.toString();
  }

  private static String row(Metrics metrics) {
    return row(
        metrics.type(),
        String.valueOf(metrics.truePositives()),
        String.valueOf(metrics.falsePositives()),
        String.valueOf(metrics.falseNegatives()),
        String.valueOf(metrics.trueNegatives()),
        format(metrics.precision()),
        format(metrics.recall()));
  }

  private static String row(String... cells) {
    return "%-28s %4s %4s %4s %4s %10s %8s%n".formatted((Object[]) cells);
  }

  private static String format(OptionalDouble value) {
    return value.isPresent() ? "%.2f".formatted(value.getAsDouble()) : "-";
  }

  private static <T> String section(String title, List<T> items, Function<T, String> describe) {
    StringBuilder section =
        new StringBuilder("\n").append(title).append(" (").append(items.size()).append(")\n");
    items.forEach(item -> section.append("  ").append(describe.apply(item)).append("\n"));
    return section.toString();
  }
}
