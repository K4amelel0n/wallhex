package wallhex.config;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

public enum Stage {
  CRAWL,
  TEST;

  public static Stage parse(String value) {
    String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
    return Arrays.stream(values())
        .filter(stage -> stage.name().equals(normalized))
        .findFirst()
        .orElseThrow(
            () ->
                new IllegalArgumentException(
                    "unknown stage '"
                        + value
                        + "', expected one of "
                        + Arrays.stream(values())
                            .map(stage -> stage.name().toLowerCase(Locale.ROOT))
                            .collect(Collectors.joining(", "))));
  }
}
