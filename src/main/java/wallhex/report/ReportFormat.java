package wallhex.report;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

public enum ReportFormat {
  JSON("json"),
  MARKDOWN("md"),
  HTML("html");

  private final String extension;

  ReportFormat(String extension) {
    this.extension = extension;
  }

  public String extension() {
    return extension;
  }

  public ReportRenderer renderer() {
    return switch (this) {
      case JSON -> new JsonReport();
      case MARKDOWN -> new MarkdownReport();
      case HTML -> new HtmlReport();
    };
  }

  public Path fileFor(Path findingsFile) {
    if (this == JSON) {
      return findingsFile;
    }
    Path fileName = findingsFile.getFileName();
    if (fileName == null) {
      throw new IllegalArgumentException("findings file must name a file: " + findingsFile);
    }
    String name = fileName.toString();
    int dot = name.lastIndexOf('.');
    String base = dot > 0 ? name.substring(0, dot) : name;
    return findingsFile.resolveSibling(base + "." + extension);
  }

  public static ReportFormat parse(String value) {
    String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
    return Arrays.stream(values())
        .filter(format -> format.name().equals(normalized))
        .findFirst()
        .orElseThrow(
            () ->
                new IllegalArgumentException(
                    "unknown report format '"
                        + value
                        + "', expected one of "
                        + Arrays.stream(values())
                            .map(format -> format.name().toLowerCase(Locale.ROOT))
                            .collect(Collectors.joining(", "))));
  }
}
