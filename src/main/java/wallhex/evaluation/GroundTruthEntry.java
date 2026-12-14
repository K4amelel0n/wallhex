package wallhex.evaluation;

import java.util.List;
import java.util.Objects;

public record GroundTruthEntry(
    String id,
    String method,
    String path,
    String param,
    String location,
    String scheme,
    String vulnType,
    boolean vulnerable,
    List<String> techniques) {

  public static final String ANY_SCHEME = "any";

  public GroundTruthEntry {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(location, "location");
    Objects.requireNonNull(vulnType, "vulnType");
    scheme = scheme == null ? ANY_SCHEME : scheme;
    techniques = techniques == null ? List.of() : List.copyOf(techniques);
  }

  public boolean appliesTo(String scannedScheme) {
    return scheme.equals(ANY_SCHEME) || scheme.equalsIgnoreCase(scannedScheme);
  }

  public String describe() {
    String where =
        switch (location) {
          case "COOKIE" -> "cookie " + param;
          case "ENDPOINT" -> method + " " + path;
          default -> method + " " + path + " " + location + " " + param;
        };
    return id + "  " + where;
  }
}
