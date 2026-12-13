package wallhex.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class OutputArchiveTest {

  private static final Instant MODIFIED = Instant.parse("2026-12-13T14:25:01Z");

  private final OutputArchive archive = new OutputArchive(ZoneOffset.UTC);

  @TempDir Path dir;

  @Nested
  class Archive {

    @Test
    void shouldDoNothingWhenFileIsMissing() throws IOException {
      Path file = dir.resolve("wallhex-requests.json");

      assertEquals(Optional.empty(), archive.archive(file));
      assertFalse(Files.exists(dir.resolve(OutputArchive.DIRECTORY)));
    }

    @Test
    void shouldMoveFileToArchiveWithTimestamp() throws IOException {
      Path file = existingFile("wallhex-requests.json", "previous run");

      Optional<Path> archived = archive.archive(file);

      Path expected = dir.resolve("archive/wallhex-requests-20261213-142501.json");
      assertEquals(Optional.of(expected), archived);
      assertFalse(Files.exists(file));
      assertEquals("previous run", Files.readString(expected));
    }

    @Test
    void shouldReuseExistingArchiveDirectory() throws IOException {
      Files.createDirectories(dir.resolve(OutputArchive.DIRECTORY));
      Path file = existingFile("crawl-stats.json", "{}");

      archive.archive(file);

      assertTrue(Files.exists(dir.resolve("archive/crawl-stats-20261213-142501.json")));
    }

    @Test
    void shouldFailOnCollisionAndKeepOriginal() throws IOException {
      Path file = existingFile("wallhex-findings.json", "latest");
      Path taken = dir.resolve("archive/wallhex-findings-20261213-142501.json");
      Files.createDirectories(taken.getParent());
      Files.writeString(taken, "older");

      IOException error = assertThrows(IOException.class, () -> archive.archive(file));

      assertEquals("Cannot archive " + file + ": " + taken + " already exists", error.getMessage());
      assertSame(FileAlreadyExistsException.class, error.getCause().getClass());
      assertEquals("latest", Files.readString(file));
      assertEquals("older", Files.readString(taken));
    }

    private Path existingFile(String name, String content) throws IOException {
      Path file = dir.resolve(name);
      Files.writeString(file, content);
      Files.setLastModifiedTime(file, FileTime.from(MODIFIED));
      return file;
    }
  }

  @Nested
  class ArchivePathOf {

    @ParameterizedTest(name = "{0}")
    @CsvSource({
      "wallhex-requests.json, wallhex-requests-20261213-142501.json",
      "findings, findings-20261213-142501",
      "report.tar.gz, report.tar-20261213-142501.gz",
      ".env, .env-20261213-142501"
    })
    void shouldInsertTimestampBeforeLastExtension(String name, String expected) {
      Path file = dir.resolve(name);

      assertEquals(dir.resolve("archive").resolve(expected), archive.archivePathOf(file, MODIFIED));
    }

    @Test
    void shouldResolveArchiveNextToFileWithoutDirectory() {
      Path file = Path.of("wallhex-findings.json");

      assertEquals(
          Path.of("archive/wallhex-findings-20261213-142501.json").toAbsolutePath(),
          archive.archivePathOf(file, MODIFIED));
    }

    @Test
    void shouldFormatTimestampInGivenZone() {
      OutputArchive warsaw = new OutputArchive(ZoneId.of("Europe/Warsaw"));

      assertEquals(
          dir.resolve("archive/wallhex-requests-20261213-152501.json"),
          warsaw.archivePathOf(dir.resolve("wallhex-requests.json"), MODIFIED));
    }
  }
}
