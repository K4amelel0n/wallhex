package wallhex.crawler.graph;

import java.util.List;
import wallhex.crawler.model.ElementTarget;

public record ReplayPlan(String startUrl, List<ElementTarget> actions) {

  public ReplayPlan {
    actions = List.copyOf(actions);
  }
}
