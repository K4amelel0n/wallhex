package wallhex.evaluation;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public record EndpointTimeline(Map<Endpoint, Instant> firstSeen, int untimed) {

  public static final List<Duration> BUDGETS =
      List.of(Duration.ofMinutes(2), Duration.ofMinutes(5), Duration.ofMinutes(10));
  public static final Duration CURVE_WINDOW = Duration.ofSeconds(30);

  public EndpointTimeline {
    if (firstSeen == null) {
      throw new IllegalArgumentException("firstSeen must not be null");
    }
    if (untimed < 0) {
      throw new IllegalArgumentException("untimed must not be negative");
    }
    firstSeen = Map.copyOf(firstSeen);
  }

  public static EndpointTimeline of(AttackSurface surface) {
    return new EndpointTimeline(
        surface.firstSeen(), surface.endpoints().size() - surface.firstSeen().size());
  }

  public int countWithin(Duration budget) {
    Instant start = start();
    if (start == null) {
      return 0;
    }
    return (int)
        firstSeen.values().stream()
            .filter(seen -> Duration.between(start, seen).compareTo(budget) <= 0)
            .count();
  }

  public Duration span() {
    Instant start = start();
    if (start == null) {
      return Duration.ZERO;
    }
    Instant last = firstSeen.values().stream().max(Comparator.naturalOrder()).orElse(start);
    return Duration.between(start, last);
  }

  public static String budgetTable(
      String firstName, EndpointTimeline first, String secondName, EndpointTimeline second) {
    StringBuilder table = new StringBuilder();
    table.append("%-24s %10s %10s%n".formatted("dynamic endpoints by time", firstName, secondName));
    for (Duration budget : BUDGETS) {
      table.append(
          "%-24s %10d %10d%n"
              .formatted(
                  "after " + budget.toMinutes() + " min",
                  first.countWithin(budget),
                  second.countWithin(budget)));
    }
    table.append(
        "%-24s %10d %10d%n"
            .formatted(
                "last new endpoint (s)", first.span().toSeconds(), second.span().toSeconds()));
    table.append(
        "%-24s %10d %10d%n".formatted("without timestamp", first.untimed(), second.untimed()));
    return table.toString();
  }

  public static String curveCsv(
      String firstName, EndpointTimeline first, String secondName, EndpointTimeline second) {
    Duration last = first.span().compareTo(second.span()) >= 0 ? first.span() : second.span();
    long windows = (last.toMillis() + CURVE_WINDOW.toMillis() - 1) / CURVE_WINDOW.toMillis();
    List<String> lines = new ArrayList<>();
    lines.add("seconds," + firstName + "," + secondName);
    for (long i = 0; i <= windows; i++) {
      Duration at = CURVE_WINDOW.multipliedBy(i);
      lines.add(at.toSeconds() + "," + first.countWithin(at) + "," + second.countWithin(at));
    }
    return String.join("\n", lines) + "\n";
  }

  private Instant start() {
    return firstSeen.values().stream().min(Comparator.naturalOrder()).orElse(null);
  }
}
