package wallhex.engine.finding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static wallhex.engine.finding.FindingFixtures.cookie;
import static wallhex.engine.finding.FindingFixtures.endpoint;
import static wallhex.engine.finding.FindingFixtures.host;
import static wallhex.engine.finding.FindingFixtures.parameter;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

public class FindingLocationTest {

  @Nested
  class Host {

    @Test
    void shouldEqualSameHostIgnoringCase() {
      assertThat(host("App.Test")).isEqualTo(host("app.test"));
    }

    @Test
    void shouldRejectBlankHost() {
      assertThatThrownBy(() -> host(" ")).isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  class Cookie {

    @Test
    void shouldEqualSameHostIgnoringCase() {
      assertThat(cookie("App.Test", "id")).isEqualTo(cookie("app.test", "id"));
    }

    @Test
    void shouldDifferByNameCase() {
      assertThat(cookie("app.test", "ID")).isNotEqualTo(cookie("app.test", "id"));
    }

    @Test
    void shouldRejectBlankName() {
      assertThatThrownBy(() -> cookie("app.test", " "))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  class Endpoint {

    @Test
    void shouldEqualSameMethodAndPath() {
      assertThat(endpoint("GET", "/p/{id}")).isEqualTo(endpoint("GET", "/p/{id}"));
    }
  }

  @Nested
  class Parameter {

    @Test
    void shouldEqualSameInsertionPointKey() {
      assertThat(parameter("/search", "q")).isEqualTo(parameter("/search", "q"));
    }

    @Test
    void shouldDifferByName() {
      assertThat(parameter("/search", "q")).isNotEqualTo(parameter("/search", "page"));
    }
  }
}
