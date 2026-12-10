package wallhex.engine.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import wallhex.crawler.capture.CapturedRequest;

public record Representatives(
    List<CapturedRequest> requests, List<InsertionPoint> insertionPoints) {

  public Representatives {
    requests = List.copyOf(requests);
    insertionPoints = List.copyOf(insertionPoints);
  }

  public static Representatives from(List<CapturedRequest> requests, RequestExclusions exclusions) {
    Map<EndpointKey, CapturedRequest> endpoints = new LinkedHashMap<>();
    Map<InsertionPointKey, InsertionPoint> points = new LinkedHashMap<>();
    for (CapturedRequest request : requests) {
      if (exclusions.excludes(request)) {
        continue;
      }
      endpoints.putIfAbsent(EndpointKey.of(request), request);
      for (InsertionPoint point : InsertionPointExtractor.extract(request)) {
        points.putIfAbsent(point.key(), point);
      }
    }
    return new Representatives(List.copyOf(endpoints.values()), List.copyOf(points.values()));
  }
}
