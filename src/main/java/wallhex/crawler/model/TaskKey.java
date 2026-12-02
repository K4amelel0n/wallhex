package wallhex.crawler.model;

import wallhex.crawler.graph.StateFingerprint;

public record TaskKey(StateFingerprint sourceState, String actionIdentityKey) {}
