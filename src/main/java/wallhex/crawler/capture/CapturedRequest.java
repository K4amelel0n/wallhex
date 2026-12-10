package wallhex.crawler.capture;

import java.util.Map;

public record CapturedRequest(
    String url,
    String method,
    String body,
    String resourceType,
    Map<String, String> headers,
    CapturedResponse response) {

  public CapturedRequest {
    headers = headers == null ? Map.of() : Map.copyOf(headers);
  }

  public CapturedRequest(
      String url, String method, String body, String resourceType, Map<String, String> headers) {
    this(url, method, body, resourceType, headers, null);
  }

  public CapturedRequest(String url, String method, String body, String resourceType) {
    this(url, method, body, resourceType, Map.of(), null);
  }
}
