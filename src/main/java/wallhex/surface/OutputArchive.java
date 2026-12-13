package wallhex.surface;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.Optional;

public final class OutputArchive {

  public static final String DIRECTORY = "archive";

  private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

  private final ZoneId zone;

  public OutputArchive(ZoneId zone) {
    this.zone = Objects.requireNonNull(zone, "zone");
  }

  public Optional<Path> archive(Path file) throws IOException {
    if (!Files.exists(file)) {
      return Optional.empty();
    }
    Path target = archivePathOf(file, Files.getLastModifiedTime(file).toInstant());
    Files.createDirectories(target.getParent());
    try {
      Files.move(file, target);
    } catch (FileAlreadyExistsException e) {
      throw new IOException("Cannot archive " + file + ": " + target + " already exists", e);
    }
    return Optional.of(target);
  }

  Path archivePathOf(Path file, Instant modified) {
    String name = file.getFileName().toString();
    String suffix = "-" + TIMESTAMP.format(modified.atZone(zone));
    int dot = name.lastIndexOf('.');
    String archivedName =
        dot > 0 ? name.substring(0, dot) + suffix + name.substring(dot) : name + suffix;
    return file.toAbsolutePath().resolveSibling(DIRECTORY).resolve(archivedName);
  }
}
