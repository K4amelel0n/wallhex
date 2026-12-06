package wallhex.crawler.model;

public record PageForm(String pageUrl, FormTarget form) {

  public PageForm {
    if (pageUrl == null || pageUrl.isBlank()) {
      throw new IllegalArgumentException("pageUrl must not be blank");
    }
    if (form == null) {
      throw new IllegalArgumentException("form must not be null");
    }
  }
}
