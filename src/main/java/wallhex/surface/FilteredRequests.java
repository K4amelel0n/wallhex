package wallhex.surface;

import java.util.ArrayList;
import java.util.List;
import wallhex.crawler.capture.CapturedRequest;

public record FilteredRequests(
    List<CapturedRequest> testable,
    List<CapturedRequest> staticRequests,
    List<CapturedRequest> unanswered) {

  public FilteredRequests {
    testable = List.copyOf(testable);
    staticRequests = List.copyOf(staticRequests);
    unanswered = List.copyOf(unanswered);
  }

  public static FilteredRequests from(List<CapturedRequest> requests) {
    List<CapturedRequest> testable = new ArrayList<>();
    List<CapturedRequest> staticRequests = new ArrayList<>();
    List<CapturedRequest> unanswered = new ArrayList<>();
    for (CapturedRequest request : requests) {
      if (request.response() == null) {
        unanswered.add(request);
      } else if (StaticResource.isStatic(pathOf(request.url()))) {
        staticRequests.add(request);
      } else {
        testable.add(request);
      }
    }
    return new FilteredRequests(testable, staticRequests, unanswered);
  }

  static String pathOf(String url) {
    if (url == null) {
      return null;
    }
    String path = url;
    int hash = path.indexOf('#');
    if (hash >= 0) {
      path = path.substring(0, hash);
    }
    int query = path.indexOf('?');
    if (query >= 0) {
      path = path.substring(0, query);
    }
    int scheme = path.indexOf("://");
    if (scheme >= 0) {
      int pathStart = path.indexOf('/', scheme + 3);
      path = pathStart < 0 ? "/" : path.substring(pathStart);
    }
    return path.replaceAll("/+$", "");
  }
}
