package wallhex.engine.finding;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

public class VulnTypeTest {

  @Nested
  class References {

    @ParameterizedTest(name = "{0}")
    @EnumSource(VulnType.class)
    void shouldLinkCweAndOwaspCategory(VulnType type) {
      assertThat(type.references())
          .containsExactly(
              "https://cwe.mitre.org/data/definitions/" + type.cwe() + ".html",
              type.category().url());
    }
  }

  @Nested
  class Remediation {

    @ParameterizedTest(name = "{0}")
    @EnumSource(VulnType.class)
    void shouldNotBeBlank(VulnType type) {
      assertThat(type.remediation()).isNotBlank();
    }
  }
}
