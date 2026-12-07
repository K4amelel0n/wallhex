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

  private static final Endpoint PARENT = new Endpoint("GET", "/rest");
  private static final Endpoint MAIN_JS = new Endpoint("GET", "/main.js");
  private static final Endpoint LOGO = new Endpoint("GET", "/logo.png");
  private static final Endpoint STYLES = new Endpoint("GET", "/styles.css");

  private final AttackSurface wallhex =
      new AttackSurface(Set.of(SEARCH, CHAT), Set.of(MAIN_JS, LOGO), Set.of(), Set.of());
  private final AttackSurface zap =
      new AttackSurface(Set.of(SEARCH, LOGIN), Set.of(MAIN_JS, STYLES), Set.of(PARENT), Set.of());

  @Nested
  class Of {

    @Test
    void shouldSplitEndpointsIntoCommonAndOnlySides() {
      SurfaceComparison comparison = SurfaceComparison.of(wallhex, zap);

      assertEquals(Set.of(SEARCH), comparison.commonEndpoints());
      assertEquals(Set.of(CHAT), comparison.onlyFirstEndpoints());
      assertEquals(Set.of(LOGIN), comparison.onlySecondEndpoints());
    }

    @Test
    void shouldSplitStaticEndpointsSeparatelyFromDynamicOnes() {
      SurfaceComparison comparison = SurfaceComparison.of(wallhex, zap);

      assertEquals(Set.of(MAIN_JS), comparison.commonStaticEndpoints());
      assertEquals(Set.of(LOGO), comparison.onlyFirstStaticEndpoints());
      assertEquals(Set.of(STYLES), comparison.onlySecondStaticEndpoints());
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
    void shouldListStaticEndpointsInAuxiliarySections() {
      String report = SurfaceComparison.of(wallhex, zap).report("wallhex", "zap");

      assertTrue(report.contains("== STATIC ENDPOINTS common (1) ==\nGET /main.js\n"));
      assertTrue(report.contains("== STATIC ENDPOINTS only wallhex (1) ==\nGET /logo.png\n"));
      assertTrue(report.contains("== STATIC ENDPOINTS only zap (1) ==\nGET /styles.css\n"));
    }

    @Test
    void shouldListExcludedEndpointsPerTool() {
      String report = SurfaceComparison.of(wallhex, zap).report("wallhex", "zap");

      assertTrue(report.contains("== EXCLUDED wallhex (no response) (0) ==\n"));
      assertTrue(report.contains("== EXCLUDED zap (no response) (1) ==\nGET /rest\n"));
    }

    @Test
    void shouldNotMentionVectors() {
      String report = SurfaceComparison.of(wallhex, zap).report("wallhex", "zap");

      assertTrue(!report.contains("VECTORS"));
    }
  }
}
