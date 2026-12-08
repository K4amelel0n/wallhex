package wallhex.engine.finding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static wallhex.engine.finding.FindingFixtures.exchange;
import static wallhex.engine.finding.FindingFixtures.host;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class FindingTest {

  @Nested
  class Create {

    @ParameterizedTest(name = "{0}")
    @ValueSource(doubles = {-0.1, 1.1, Double.NaN})
    void shouldRejectConfidenceOutsideZeroToOne(double confidence) {
      assertThatThrownBy(
              () ->
                  new Finding(
                      VulnType.MISSING_HSTS,
                      host("app.test"),
                      exchange("https://app.test/"),
                      "",
                      confidence))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(doubles = {0.0, 0.5, 1.0})
    void shouldAcceptConfidenceFromZeroToOne(double confidence) {
      Finding finding =
          new Finding(
              VulnType.MISSING_HSTS,
              host("app.test"),
              exchange("https://app.test/"),
              "",
              confidence);

      assertThat(finding.confidence()).isEqualTo(confidence);
    }

    @Test
    void shouldRejectMissingExchange() {
      assertThatThrownBy(() -> new Finding(VulnType.MISSING_HSTS, host("app.test"), null, "", 1.0))
          .isInstanceOf(NullPointerException.class);
    }
  }
}
