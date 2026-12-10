package wallhex.crawler.browser;

public record ElementTarget(String selector, String identityKey, String expectedText, String href) {

  public ElementTarget(String selector, String identityKey, String expectedText) {
    this(selector, identityKey, expectedText, null);
  }
}
