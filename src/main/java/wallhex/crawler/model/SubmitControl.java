package wallhex.crawler.model;

public record SubmitControl(String selector, String text) {

  public SubmitControl {
    if (selector == null || selector.isBlank()) {
      throw new IllegalArgumentException("selector must not be blank");
    }
    if (text == null) {
      throw new IllegalArgumentException("text must not be null");
    }
  }
}
