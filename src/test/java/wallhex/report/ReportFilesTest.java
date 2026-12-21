package wallhex.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static wallhex.report.ReportFixtures.report;
import static wallhex.report.ReportFixtures.sqlInjection;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReportFilesTest {

  @TempDir Path dir;

  @Nested
  class Write {

    @Test
    void shouldWriteOneFilePerFormat() throws IOException {
      Path findings = dir.resolve("out/findings.json");
      ReportFiles files = new ReportFiles(findings, EnumSet.allOf(ReportFormat.class));

      files.write(report(sqlInjection()));

      assertThat(dir.resolve("out")).isDirectoryContaining("glob:**/findings.json");
      assertThat(dir.resolve("out/findings.md")).content().startsWith("# Wallhex report");
      assertThat(dir.resolve("out/findings.html")).content().startsWith("<!doctype html>");
    }

    @Test
    void shouldWriteOnlyChosenFormats() throws IOException {
      Path findings = dir.resolve("findings.json");

      new ReportFiles(findings, Set.of(ReportFormat.HTML)).write(report());

      try (var listing = Files.list(dir)) {
        assertThat(listing).containsExactly(dir.resolve("findings.html"));
      }
    }

    @Test
    void shouldReturnWrittenFilesInFormatOrder() throws IOException {
      Path findings = dir.resolve("findings.json");
      ReportFiles files = new ReportFiles(findings, Set.of(ReportFormat.HTML, ReportFormat.JSON));

      assertThat(files.write(report())).containsExactly(findings, dir.resolve("findings.html"));
    }
  }

  @Nested
  class Constructor {

    @Test
    void shouldRejectEmptyFormats() {
      assertThatThrownBy(() -> new ReportFiles(dir.resolve("findings.json"), Set.of()))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}
