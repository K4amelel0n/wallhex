package wallhex.crawler.browser;

import static wallhex.crawler.util.UrlNormalizer.normalizeUrl;

public final class ElementIdentity {

  private static final String SEPARATOR = "|";

  private ElementIdentity() {}

  public static String identityKey(String pageUrl, ObservedElement element) {
    return String.join(
        SEPARATOR,
        normalizeUrl(pageUrl),
        element.tagName(),
        element.hasStableId() ? element.id() : "",
        normalizeUrl(element.href()),
        element.accessibleName());
  }
}
