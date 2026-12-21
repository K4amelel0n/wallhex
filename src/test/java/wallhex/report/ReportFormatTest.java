package wallhex.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ReportFormatTest {

  @Nested
  class Parse {

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"json", "JSON", " Json "})
    void shouldIgnoreCaseAndWhitespace(String value) {
      assertThat(ReportFormat.parse(value)).isEqualTo(ReportFormat.JSON);
    }

    @Test
    void shouldRejectUnknownFormat() {
      assertThatThrownBy(() -> ReportFormat.parse("pdf"))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("json, markdown, html");
    }
  }

  @Nested
  class FileFor {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
      "JSON, out/findings.json",
      "MARKDOWN, out/findings.md",
      "HTML, out/findings.html",
    })
    void shouldReplaceExtensionOfFindingsFile(ReportFormat format, String expected) {
      assertThat(format.fileFor(Path.of("out/findings.json"))).isEqualTo(Path.of(expected));
    }

    @Test
    void shouldAppendExtensionWhenFindingsFileHasNone() {
      assertThat(ReportFormat.HTML.fileFor(Path.of("findings")))
          .isEqualTo(Path.of("findings.html"));
    }

    @Test
    void shouldKeepJsonFileAsConfigured() {
      assertThat(ReportFormat.JSON.fileFor(Path.of("out/findings")))
          .isEqualTo(Path.of("out/findings"));
    }
  }
}
