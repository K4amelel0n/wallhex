package wallhex.report;

import static org.assertj.core.api.Assertions.assertThat;
import static wallhex.report.ReportFixtures.XSS;
import static wallhex.report.ReportFixtures.reflectedXss;
import static wallhex.report.ReportFixtures.report;
import static wallhex.report.ReportFixtures.sqlInjection;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class MarkdownReportTest {

  private final MarkdownReport renderer = new MarkdownReport();

  @Nested
  class Render {

    @Test
    void shouldKeepTargetContentUnescapedInsideCodeBlocks() {
      String markdown = renderer.render(report(reflectedXss()));

      assertThat(markdown)
          .contains("~~~\npayload reflected: " + XSS + "\n~~~")
          .doesNotContain("&lt;");
    }

    @Test
    void shouldListSeverityCounts() {
      String markdown = renderer.render(report(sqlInjection()));

      assertThat(markdown)
          .contains("| HIGH | 1 |")
          .contains("| MEDIUM | 0 |")
          .contains(
              "| [A05:2025 Injection](https://top10.owasp.org/2025/A05_2025-Injection/) | 1 |");
    }

    @Test
    void shouldDescribeEachFinding() {
      String markdown = renderer.render(report(sqlInjection()));

      assertThat(markdown)
          .contains("### 1. SQL injection (HIGH)")
          .contains("- **Location:** GET /search, query parameter q")
          .contains("- **CWE:** [CWE-89](https://cwe.mitre.org/data/definitions/89.html)")
          .contains("- **Confidence:** 0.90")
          .contains("GET https://app.test/search?q=%27\naccept: text/html\n~~~");
    }

    @Test
    void shouldSayNoFindingsWhenEmpty() {
      String markdown = renderer.render(report());

      assertThat(markdown).contains("No findings.").doesNotContain("OWASP Top 10:2025");
    }
  }
}
