package wallhex.crawler.graph;

import wallhex.crawler.model.ElementTarget;

public record StateTransition(StateFingerprint from, ElementTarget action, StateFingerprint to) {

  public boolean changedUrl() {
    return !from.url().equals(to.url());
  }
}
