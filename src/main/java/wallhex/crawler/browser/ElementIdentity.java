package wallhex.crawler.browser;

import static wallhex.crawler.util.UrlNormalizer.normalizeUrl;

import java.util.regex.Pattern;

public final class ElementIdentity {

  private static final String SEPARATOR = "|";

  private static final Pattern DIGITS = Pattern.compile("\\d+");

  private ElementIdentity() {}

  public static String normalizeName(String name) {
    return name == null ? "" : DIGITS.matcher(name).replaceAll("#");
  }

  public static String identityKey(ObservedElement element) {
    return String.join(
        SEPARATOR,
        element.tagName(),
        element.hasStableId() ? element.id() : "",
        normalizeUrl(element.href()),
        normalizeName(element.accessibleName()));
  }
}
