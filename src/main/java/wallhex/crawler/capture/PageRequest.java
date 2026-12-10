package wallhex.crawler.capture;

public record PageRequest(String pageUrl, CapturedRequest request) {

  public PageRequest {
    if (pageUrl == null || pageUrl.isBlank()) {
      throw new IllegalArgumentException("pageUrl must not be blank");
    }
    if (request == null) {
      throw new IllegalArgumentException("request must not be null");
    }
  }
}
