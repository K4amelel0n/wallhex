package wallhex.crawler.graph;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.ElementTarget;
import wallhex.crawler.util.UrlNormalizer;

public record StateFingerprint(String url, Set<String> selectors) {

  public StateFingerprint {
    url = UrlNormalizer.normalizeUrl(url);
    selectors = Set.copyOf(selectors);
  }

  public StateFingerprint(String url, List<ElementTarget> elements) {
    this(
        url,
        elements.stream().map(ElementTarget::selector).collect(Collectors.toUnmodifiableSet()));
  }

  public StateFingerprint(BrowserObservation observation) {
    this(observation.url(), observation.interactionCandidates());
  }
}
