package wallhex.report;

import static org.assertj.core.api.Assertions.assertThat;
import static wallhex.report.ReportFixtures.XSS;
import static wallhex.report.ReportFixtures.reflectedXss;
import static wallhex.report.ReportFixtures.report;
import static wallhex.report.ReportFixtures.sqlInjection;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class HtmlReportTest {

  private final HtmlReport renderer = new HtmlReport();

  @Nested
  class Render {

    @Test
    void shouldEscapePayloadsFromTarget() {
      String html = renderer.render(report(reflectedXss()));

      assertThat(html)
          .doesNotContain(XSS)
          .contains("payload reflected: &lt;script&gt;alert(1)&lt;/script&gt;")
          .contains("q&#x3D;&lt;script&gt;")
          .contains("&lt;p&gt;&lt;script&gt;");
    }

    @Test
    void shouldShowRunMetadata() {
      String html = renderer.render(report(sqlInjection()));

      assertThat(html)
          .contains("<title>Wallhex report: http://app.test</title>")
          .contains("Generated 2026-12-21T10:15:30Z")
          .contains("Failed test tasks: 2");
    }

    @Test
    void shouldLinkSummaryRowToFindingDetails() {
      String html = renderer.render(report(sqlInjection()));

      assertThat(html)
          .contains("<a href=\"#finding-1\">SQL injection</a>")
          .contains("id=\"finding-1\"")
          .contains("GET /search, query parameter q");
    }

    @Test
    void shouldCountFindingsPerCategory() {
      String html = renderer.render(report(sqlInjection(), reflectedXss()));

      assertThat(html).containsPattern("A05:2025 Injection</a></td><td class=\"num\">2</td>");
    }

    @Test
    void shouldSayNoFindingsWhenEmpty() {
      String html = renderer.render(report());

      assertThat(html).contains("No findings.").doesNotContain("OWASP Top 10:2025</h2>");
    }
  }
}
