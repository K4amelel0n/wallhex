package wallhex.crawler.capture;

import java.util.Map;

public record CapturedResponse(
    int status, Map<String, String> headers, long length, double durationMs) {

  public static final long UNKNOWN = -1;

  public CapturedResponse {
    headers = headers == null ? Map.of() : Map.copyOf(headers);
  }

  public String contentType() {
    return headers.get("content-type");
  }
}
