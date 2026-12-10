package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

public class EndpointTimelineTest {

  private static final Instant START = Instant.parse("2026-12-10T12:00:00Z");

  private static final EndpointTimeline TIMELINE =
      new EndpointTimeline(
          Map.of(
              new Endpoint("GET", "/a"), START.plusSeconds(10),
              new Endpoint("GET", "/b"), START.plusSeconds(130),
              new Endpoint("GET", "/c"), START.plusSeconds(310),
              new Endpoint("GET", "/d"), START),
          1);

  private static final EndpointTimeline EMPTY = new EndpointTimeline(Map.of(), 0);

  @Nested
  class CountWithin {

    @Test
    void shouldCountFromFirstEndpoint() {
      assertEquals(2, TIMELINE.countWithin(Duration.ofMinutes(2)));
    }

    @Test
    void shouldIncludeEndpointExactlyAtTheBudget() {
      assertEquals(2, TIMELINE.countWithin(Duration.ofSeconds(10)));
    }

    @Test
    void shouldCountEverythingWithinLongBudget() {
      assertEquals(4, TIMELINE.countWithin(Duration.ofMinutes(10)));
    }

    @Test
    void shouldCountNothingWithoutTimes() {
      assertEquals(0, EMPTY.countWithin(Duration.ofMinutes(10)));
    }
  }

  @Nested
  class Span {

    @Test
    void shouldMeasureFromFirstToLastEndpoint() {
      assertEquals(Duration.ofSeconds(310), TIMELINE.span());
    }

    @Test
    void shouldBeZeroWithoutTimes() {
      assertEquals(Duration.ZERO, EMPTY.span());
    }
  }

  @Nested
  class Of {

    @Test
    void shouldCountDynamicEndpointsWithoutTime() {
      AttackSurface surface =
          new AttackSurface(
              Set.of(new Endpoint("GET", "/a"), new Endpoint("GET", "/b")),
              Set.of(),
              Set.of(),
              Set.of(),
              Map.of(new Endpoint("GET", "/a"), START));

      EndpointTimeline timeline = EndpointTimeline.of(surface);

      assertEquals(1, timeline.untimed());
      assertEquals(Map.of(new Endpoint("GET", "/a"), START), timeline.firstSeen());
    }

    @Test
    void shouldRejectNegativeUntimed() {
      assertThrows(IllegalArgumentException.class, () -> new EndpointTimeline(Map.of(), -1));
    }
  }

  @Nested
  class CurveCsv {

    @Test
    void shouldWriteOneRowPerWindowUpToTheLastEndpoint() {
      String csv = EndpointTimeline.curveCsv("wallhex", TIMELINE, "zap", EMPTY);

      assertEquals(
          """
          seconds,wallhex,zap
          0,1,0
          30,2,0
          60,2,0
          90,2,0
          120,2,0
          150,3,0
          180,3,0
          210,3,0
          240,3,0
          270,3,0
          300,3,0
          330,4,0
          """,
          csv);
    }

    @Test
    void shouldWriteOnlyTheZeroRowWithoutTimes() {
      assertEquals(
          "seconds,wallhex,zap\n0,0,0\n",
          EndpointTimeline.curveCsv("wallhex", EMPTY, "zap", EMPTY));
    }
  }

  @Nested
  class BudgetTable {

    @Test
    void shouldListBothToolsAtEveryBudget() {
      String table = EndpointTimeline.budgetTable("wallhex", TIMELINE, "zap", EMPTY);

      assertEquals(
          """
          dynamic endpoints by time    wallhex        zap
          after 2 min                       2          0
          after 5 min                       3          0
          after 10 min                      4          0
          last new endpoint (s)           310          0
          without timestamp                 1          0
          """,
          table);
    }
  }
}
