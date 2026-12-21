package wallhex.report;

import static org.assertj.core.api.Assertions.assertThat;
import static wallhex.engine.finding.FindingFixtures.cookie;
import static wallhex.engine.finding.FindingFixtures.finding;
import static wallhex.engine.finding.FindingFixtures.host;
import static wallhex.engine.finding.FindingFixtures.parameter;
import static wallhex.report.ReportFixtures.report;
import static wallhex.report.ReportFixtures.sqlInjection;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import wallhex.engine.finding.Finding;
import wallhex.engine.finding.VulnType;

class JsonReportTest {

  private static JsonNode render(Finding... findings) {
    return JsonMapper.builder().build().readTree(new JsonReport().render(report(findings)));
  }

  @Nested
  class Render {

    @Test
    void shouldWriteRequiredFieldsForEachFinding() {
      JsonNode entry = render(sqlInjection()).get(0);

      assertThat(entry.get("type").asString()).isEqualTo("SQL_INJECTION");
      assertThat(entry.get("cwe").asString()).isEqualTo("CWE-89");
      assertThat(entry.get("owasp").asString()).isEqualTo("A05:2025 Injection");
      assertThat(entry.get("severity").asString()).isEqualTo("HIGH");
      assertThat(entry.get("remediation").asString()).isNotBlank();
      assertThat(entry.get("request").get("uri").asString())
          .isEqualTo("https://app.test/search?q=%27");
      assertThat(entry.get("response").get("status").asInt()).isEqualTo(200);
      assertThat(entry.get("response").get("body").asString()).isEqualTo("<html></html>");
      assertThat(entry.get("evidence").asString()).isEqualTo("SQL syntax error");
      assertThat(entry.get("confidence").asDouble()).isEqualTo(0.9);
    }

    @Test
    void shouldWriteTopLevelArray() {
      assertThat(render().isArray()).isTrue();
    }

    @Test
    void shouldWriteInsertionPointLocation() {
      JsonNode location =
          render(finding(VulnType.SQL_INJECTION, parameter("/search", "q"), 0.9))
              .get(0)
              .get("location");

      assertThat(location.get("level").asString()).isEqualTo("insertion-point");
      assertThat(location.get("method").asString()).isEqualTo("GET");
      assertThat(location.get("path").asString()).isEqualTo("/search");
      assertThat(location.get("parameterIn").asString()).isEqualTo("QUERY");
      assertThat(location.get("name").asString()).isEqualTo("q");
    }

    @Test
    void shouldWriteHostLocation() {
      JsonNode location =
          render(finding(VulnType.MISSING_HSTS, host("app.test"), 1.0)).get(0).get("location");

      assertThat(location.get("level").asString()).isEqualTo("host");
      assertThat(location.get("host").asString()).isEqualTo("app.test");
    }

    @Test
    void shouldWriteCookieLocation() {
      JsonNode location =
          render(finding(VulnType.COOKIE_WITHOUT_HTTPONLY, cookie("app.test", "PHPSESSID"), 1.0))
              .get(0)
              .get("location");

      assertThat(location.get("level").asString()).isEqualTo("cookie");
      assertThat(location.get("host").asString()).isEqualTo("app.test");
      assertThat(location.get("name").asString()).isEqualTo("PHPSESSID");
    }
  }
}
