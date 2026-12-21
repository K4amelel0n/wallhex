package wallhex.report;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class ReportFiles {

  private final Path findingsFile;
  private final Set<ReportFormat> formats;

  public ReportFiles(Path findingsFile, Set<ReportFormat> formats) {
    this.findingsFile = Objects.requireNonNull(findingsFile, "findingsFile");
    Objects.requireNonNull(formats, "formats");
    if (formats.isEmpty()) {
      throw new IllegalArgumentException("formats must not be empty");
    }
    this.formats = EnumSet.copyOf(formats);
  }

  public List<Path> files() {
    return formats.stream().map(format -> format.fileFor(findingsFile)).toList();
  }

  public List<Path> write(Report report) throws IOException {
    for (ReportFormat format : formats) {
      write(format.fileFor(findingsFile), format.renderer().render(report));
    }
    return files();
  }

  private static void write(Path file, String content) throws IOException {
    Path parent = file.toAbsolutePath().getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }
    Files.writeString(file, content);
  }
}
