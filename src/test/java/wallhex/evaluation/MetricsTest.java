package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

public class MetricsTest {

  @Nested
  class Precision {

    @Test
    void shouldDivideTruePositivesByAllReported() {
      assertEquals(0.75, new Metrics("T", 3, 1, 5, 0).precision().getAsDouble());
    }

    @Test
    void shouldBeEmptyWhenNothingWasReported() {
      assertTrue(new Metrics("T", 0, 0, 2, 1).precision().isEmpty());
    }
  }

  @Nested
  class Recall {

    @Test
    void shouldDivideTruePositivesByAllVulnerable() {
      assertEquals(0.5, new Metrics("T", 2, 9, 2, 0).recall().getAsDouble());
    }

    @Test
    void shouldBeEmptyWhenNothingIsVulnerable() {
      assertTrue(new Metrics("T", 0, 1, 0, 3).recall().isEmpty());
    }
  }
}
