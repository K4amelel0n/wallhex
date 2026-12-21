package wallhex.report;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import wallhex.engine.finding.Finding;

public record Report(String target, Instant generatedAt, List<Finding> findings, int failedTasks) {

  public Report {
    Objects.requireNonNull(target, "target");
    Objects.requireNonNull(generatedAt, "generatedAt");
    Objects.requireNonNull(findings, "findings");
    if (failedTasks < 0) {
      throw new IllegalArgumentException("failedTasks must not be negative: " + failedTasks);
    }
    findings = List.copyOf(findings);
  }
}
