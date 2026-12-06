package wallhex.crawler.model;

import java.util.Map;

public record CapturedRequest(
    String url, String method, String body, String resourceType, Map<String, String> headers) {

  public CapturedRequest {
    headers = headers == null ? Map.of() : Map.copyOf(headers);
  }

  public CapturedRequest(String url, String method, String body, String resourceType) {
    this(url, method, body, resourceType, Map.of());
  }
}
