package wallhex.crawler.model;

import java.util.List;

public record BrowserObservation(String url, List<ElementTarget> interactionCandidates) {}
