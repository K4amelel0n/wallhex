package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class WallhexFindingsReaderTest {

  @TempDir Path dir;

  @Nested
  class Read {

    @Test
    void shouldReadTypeAndLocationAndIgnoreOtherFields() throws IOException {
      Path file = dir.resolve("findings.json");
      Files.writeString(
          file,
          """
          [ {
            "type" : "SQL_INJECTION",
            "title" : "SQL injection",
            "severity" : "HIGH",
            "location" : {
              "level" : "insertion-point",
              "host" : null,
              "method" : "GET",
              "path" : "/sqli/error",
              "parameterIn" : "QUERY",
              "name" : "name"
            },
            "evidence" : "SQL error after payload ')",
            "confidence" : 0.9
          }, {
            "type" : "COOKIE_WITHOUT_HTTPONLY",
            "location" : { "level" : "cookie", "host" : "localhost", "name" : "cart_id" }
          } ]
          """);

      assertEquals(
          List.of(
              new ReportedFinding(
                  "SQL_INJECTION", "insertion-point", null, "GET", "/sqli/error", "QUERY", "name"),
              new ReportedFinding(
                  "COOKIE_WITHOUT_HTTPONLY", "cookie", "localhost", null, null, null, "cart_id")),
          WallhexFindingsReader.read(file));
    }
  }
}
