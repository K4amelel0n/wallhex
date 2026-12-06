package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

public class SurfaceComparisonTest {

  private static final Endpoint SEARCH = new Endpoint("GET", "/rest/search");
  private static final Endpoint CHAT = new Endpoint("POST", "/rest/chat");
  private static final Endpoint LOGIN = new Endpoint("POST", "/rest/login");

  @Nested
  class Report {

    @Test
    void shouldListCommonAndOnlySidesSeparately() {
      AttackVector q = new AttackVector(SEARCH, VectorLocation.QUERY, "q");
      AttackVector messages = new AttackVector(CHAT, VectorLocation.BODY, "messages");
      AttackVector email = new AttackVector(LOGIN, VectorLocation.BODY, "email");
      AttackSurface wallhex = new AttackSurface(Set.of(SEARCH, CHAT), Set.of(q, messages));
      AttackSurface zap = new AttackSurface(Set.of(SEARCH, LOGIN), Set.of(q, email));

      String report = SurfaceComparison.of(wallhex, zap).report("wallhex", "zap");

      assertTrue(report.contains("== VECTORS common (1) ==\nGET /rest/search QUERY q\n"));
      assertTrue(
          report.contains("== VECTORS only wallhex (1) ==\nPOST /rest/chat BODY messages\n"));
      assertTrue(report.contains("== VECTORS only zap (1) ==\nPOST /rest/login BODY email\n"));
      assertTrue(report.contains("== ENDPOINTS common (1) ==\nGET /rest/search\n"));
      assertTrue(report.contains("== ENDPOINTS only wallhex (1) ==\nPOST /rest/chat\n"));
      assertTrue(report.contains("== ENDPOINTS only zap (1) ==\nPOST /rest/login\n"));
    }
  }
}
