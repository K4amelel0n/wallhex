package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

public class SurfaceComparisonTest {

  private static final Endpoint SEARCH = new Endpoint("GET", "/rest/search");
  private static final Endpoint CHAT = new Endpoint("POST", "/rest/chat");
  private static final Endpoint LOGIN = new Endpoint("POST", "/rest/login");

  private final AttackSurface wallhex = new AttackSurface(Set.of(SEARCH, CHAT), Set.of());
  private final AttackSurface zap = new AttackSurface(Set.of(SEARCH, LOGIN), Set.of());

  @Nested
  class Of {

    @Test
    void shouldSplitEndpointsIntoCommonAndOnlySides() {
      SurfaceComparison comparison = SurfaceComparison.of(wallhex, zap);

      assertEquals(Set.of(SEARCH), comparison.commonEndpoints());
      assertEquals(Set.of(CHAT), comparison.onlyFirstEndpoints());
      assertEquals(Set.of(LOGIN), comparison.onlySecondEndpoints());
    }
  }

  @Nested
  class Report {

    @Test
    void shouldListCommonAndOnlySidesSeparately() {
      String report = SurfaceComparison.of(wallhex, zap).report("wallhex", "zap");

      assertTrue(report.contains("== ENDPOINTS common (1) ==\nGET /rest/search\n"));
      assertTrue(report.contains("== ENDPOINTS only wallhex (1) ==\nPOST /rest/chat\n"));
      assertTrue(report.contains("== ENDPOINTS only zap (1) ==\nPOST /rest/login\n"));
    }

    @Test
    void shouldNotMentionVectors() {
      String report = SurfaceComparison.of(wallhex, zap).report("wallhex", "zap");

      assertTrue(!report.contains("VECTORS"));
    }
  }
}
