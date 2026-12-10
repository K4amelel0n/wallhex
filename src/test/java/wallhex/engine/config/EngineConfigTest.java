package wallhex.engine.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class EngineConfigTest {

  private static final Path FINDINGS = Path.of("findings.json");

  @Nested
  class Defaults {

    @Test
    void shouldCrawlAndExcludeLogoutAndDelete() {
      EngineConfig config = EngineConfig.defaults();

      assertThat(config.requestsFile()).isNull();
      assertThat(config.findingsFile()).isEqualTo(Path.of("wallhex-findings.json"));
      assertThat(config.excludedPathKeywords()).containsExactly("logout");
      assertThat(config.excludedMethods()).containsExactly("DELETE");
    }
  }

  @Nested
  class Validation {

    @Test
    void shouldRejectBlankRequestsFile() {
      assertThatThrownBy(() -> new EngineConfig(Path.of(" "), FINDINGS, List.of(), Set.of()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("requestsFile must not be blank");
    }

    @Test
    void shouldRejectBlankFindingsFile() {
      assertThatThrownBy(() -> new EngineConfig(null, Path.of(" "), List.of(), Set.of()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("findingsFile must not be blank");
    }

    @Test
    void shouldRejectMissingFindingsFile() {
      assertThatThrownBy(() -> new EngineConfig(null, null, List.of(), Set.of()))
          .isInstanceOf(NullPointerException.class)
          .hasMessageContaining("findingsFile");
    }

    @Test
    void shouldRejectBlankPathKeyword() {
      assertThatThrownBy(() -> new EngineConfig(null, FINDINGS, List.of(" "), Set.of()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("excludedPathKeywords must not contain blank entries");
    }

    @Test
    void shouldRejectBlankMethod() {
      assertThatThrownBy(() -> new EngineConfig(null, FINDINGS, List.of(), Set.of(" ")))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("excludedMethods must not contain blank entries");
    }

    @Test
    void shouldRejectMissingExclusionLists() {
      assertThatThrownBy(() -> new EngineConfig(null, FINDINGS, null, Set.of()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("excludedPathKeywords must not be null");
      assertThatThrownBy(() -> new EngineConfig(null, FINDINGS, List.of(), null))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("excludedMethods must not be null");
    }
  }
}
