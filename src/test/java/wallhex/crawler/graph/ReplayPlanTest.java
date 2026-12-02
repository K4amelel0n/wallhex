package wallhex.crawler.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.model.ElementTarget;

class ReplayPlanTest {

  private static final StateFingerprint START =
      new StateFingerprint("https://example.com/home", Set.of("#menu"));

  @Nested
  class Validation {

    @Test
    void shouldRejectNullStartState() {
      assertThrows(
          NullPointerException.class,
          () -> new ReplayPlan(null, "https://example.com/home", List.of()));
    }

    @Test
    void shouldCopyActions() {
      var actions = new ArrayList<ElementTarget>();
      var plan = new ReplayPlan(START, START.url(), actions);

      actions.add(new ElementTarget("#a", "a", ""));

      assertEquals(0, plan.actions().size());
    }
  }
}
