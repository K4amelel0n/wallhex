package wallhex.crawler.model;

import wallhex.crawler.graph.StateFingerprint;

public record CrawlTask(StateFingerprint sourceState, ElementTarget action, int depth) {

  public TaskKey key() {
    return new TaskKey(sourceState, action.identityKey());
  }
}
