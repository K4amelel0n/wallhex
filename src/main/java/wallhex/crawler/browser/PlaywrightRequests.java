package wallhex.crawler.browser;

import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.Timing;
import java.time.Instant;
import java.util.Map;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.capture.CapturedResponse;

public final class PlaywrightRequests {

  private PlaywrightRequests() {}

  public static CapturedRequest capture(Request request, Instant startedAt) {
    return new CapturedRequest(
        request.url(),
        request.method(),
        request.postData(),
        request.resourceType(),
        headersOf(request),
        responseOf(request),
        startedAt);
  }

  private static CapturedResponse responseOf(Request request) {
    Response response = request.existingResponse();
    if (response == null) {
      return null;
    }
    return new CapturedResponse(
        response.status(), responseHeadersOf(response), lengthOf(response), durationOf(request));
  }

  private static Map<String, String> responseHeadersOf(Response response) {
    try {
      return response.allHeaders();
    } catch (PlaywrightException e) {
      return response.headers();
    }
  }

  private static long lengthOf(Response response) {
    try {
      return response.body().length;
    } catch (PlaywrightException e) {
      return CapturedResponse.UNKNOWN;
    }
  }

  private static double durationOf(Request request) {
    Timing timing = request.timing();
    return timing == null || timing.responseEnd < 0 ? -1 : timing.responseEnd;
  }

  private static Map<String, String> headersOf(Request request) {
    try {
      return request.allHeaders();
    } catch (PlaywrightException e) {
      return request.headers();
    }
  }
}
