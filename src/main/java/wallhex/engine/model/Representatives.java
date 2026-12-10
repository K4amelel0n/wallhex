package wallhex.engine.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import wallhex.crawler.capture.CapturedRequest;

public record Representatives(List<Sample> samples, List<InsertionPoint> insertionPoints) {

  public Representatives {
    samples = List.copyOf(samples);
    insertionPoints = List.copyOf(insertionPoints);
  }

  public static Representatives from(List<CapturedRequest> requests, RequestExclusions exclusions) {
    Map<EndpointKey, Sample> samples = new LinkedHashMap<>();
    Map<InsertionPointKey, InsertionPoint> points = new LinkedHashMap<>();
    for (CapturedRequest request : requests) {
      if (exclusions.excludes(request)) {
        continue;
      }
      samples.putIfAbsent(EndpointKey.of(request), new Sample(request));
      for (InsertionPoint point : InsertionPointExtractor.extract(request)) {
        points.putIfAbsent(point.key(), point);
      }
    }
    return new Representatives(List.copyOf(samples.values()), List.copyOf(points.values()));
  }
}
