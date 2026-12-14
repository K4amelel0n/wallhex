package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class GroundTruthTest {

  @TempDir Path dir;

  @Nested
  class Read {

    @Test
    void shouldReadEntryWithAllFields() throws IOException {
      Path file =
          write(
              """
              entries:
                - id: sqli-error
                  method: GET
                  path: /sqli/error
                  param: name
                  location: QUERY
                  scheme: any
                  vulnType: SQL_INJECTION
                  vulnerable: true
                  techniques: [error, time]
              """);

      GroundTruthEntry entry = GroundTruth.read(file).entries().getFirst();

      assertEquals(
          new GroundTruthEntry(
              "sqli-error",
              "GET",
              "/sqli/error",
              "name",
              "QUERY",
              "any",
              "SQL_INJECTION",
              true,
              List.of("error", "time")),
          entry);
    }

    @Test
    void shouldDefaultMissingSchemeToAny() throws IOException {
      Path file =
          write(
              """
              entries:
                - id: headers-about
                  method: GET
                  path: /headers/about
                  location: ENDPOINT
                  vulnType: MISSING_SECURITY_HEADERS
                  vulnerable: false
              """);

      GroundTruthEntry entry = GroundTruth.read(file).entries().getFirst();

      assertEquals("any", entry.scheme());
      assertTrue(entry.techniques().isEmpty());
    }

    private Path write(String content) throws IOException {
      Path file = dir.resolve("ground-truth.yaml");
      Files.writeString(file, content);
      return file;
    }
  }
}
