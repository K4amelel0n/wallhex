package wallhex.surface;

import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class PathNormalizer {

  private static final Pattern ONLY_DIGITS = Pattern.compile("\\d+");

  private PathNormalizer() {}

  public static String normalize(String path) {
    String segments =
        Stream.of(path.split("/", -1))
            .filter(segment -> !segment.isEmpty())
            .map(segment -> ONLY_DIGITS.matcher(segment).matches() ? "{id}" : segment)
            .collect(Collectors.joining("/"));
    return "/" + segments;
  }
}
