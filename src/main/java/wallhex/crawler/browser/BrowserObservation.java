package wallhex.crawler.browser;

import java.util.List;

public record BrowserObservation(String url, List<ElementTarget> interactionCandidates) {}
