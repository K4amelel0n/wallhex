package wallhex.crawler.capture;

import java.time.Instant;
import java.util.Map;

public record CapturedRequest(
    String url,
    String method,
    String body,
    String resourceType,
    Map<String, String> headers,
    CapturedResponse response,
    Instant startedAt) {

  public CapturedRequest {
    headers = headers == null ? Map.of() : Map.copyOf(headers);
  }

  public CapturedRequest(
      String url,
      String method,
      String body,
      String resourceType,
      Map<String, String> headers,
      CapturedResponse response) {
    this(url, method, body, resourceType, headers, response, null);
  }

  public CapturedRequest(
      String url, String method, String body, String resourceType, Map<String, String> headers) {
    this(url, method, body, resourceType, headers, null, null);
  }

  public CapturedRequest(String url, String method, String body, String resourceType) {
    this(url, method, body, resourceType, Map.of(), null, null);
  }
}
