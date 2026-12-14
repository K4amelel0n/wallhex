package wallhex.evaluation;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record ReportedFinding(
    String type,
    String level,
    String host,
    String method,
    String path,
    String parameterIn,
    String name) {

  public ReportedFinding {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(level, "level");
  }

  public String describe() {
    return Stream.of(type, level, host, method, path, parameterIn, name)
        .filter(Objects::nonNull)
        .collect(Collectors.joining(" "));
  }
}
