package wallhex.crawler.graph;

import java.util.List;
import java.util.Objects;
import wallhex.crawler.model.ElementTarget;

public record ReplayPlan(
    StateFingerprint startState, String startUrl, List<ElementTarget> actions) {

  public ReplayPlan {
    Objects.requireNonNull(startState, "startState must not be null");
    actions = List.copyOf(actions);
  }
}
