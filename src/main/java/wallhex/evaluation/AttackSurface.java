package wallhex.evaluation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.result.CrawlResult;
import wallhex.surface.FilteredRequests;
import wallhex.surface.RequestsFile;

public record AttackSurface(
    Set<Endpoint> endpoints,
    Set<Endpoint> staticEndpoints,
    Set<Endpoint> excludedEndpoints,
    Set<AttackVector> vectors) {

  public AttackSurface {
    if (endpoints == null) {
      throw new IllegalArgumentException("endpoints must not be null");
    }
    if (staticEndpoints == null) {
      throw new IllegalArgumentException("staticEndpoints must not be null");
    }
    if (excludedEndpoints == null) {
      throw new IllegalArgumentException("excludedEndpoints must not be null");
    }
    if (vectors == null) {
      throw new IllegalArgumentException("vectors must not be null");
    }
    endpoints = Set.copyOf(endpoints);
    staticEndpoints = Set.copyOf(staticEndpoints);
    excludedEndpoints = Set.copyOf(excludedEndpoints);
    vectors = Set.copyOf(vectors);
  }

  public static AttackSurface fromRequests(List<CapturedRequest> requests) {
    FilteredRequests filtered = FilteredRequests.from(requests);
    Set<Endpoint> endpoints = new LinkedHashSet<>();
    Set<AttackVector> vectors = new LinkedHashSet<>();
    for (CapturedRequest request : filtered.testable()) {
      ExtractedRequest extracted =
          VectorExtractor.extract(request.method(), request.url(), request.body());
      endpoints.add(extracted.endpoint());
      vectors.addAll(extracted.vectors());
    }
    Set<Endpoint> staticEndpoints = new LinkedHashSet<>();
    for (CapturedRequest request : filtered.staticRequests()) {
      staticEndpoints.add(
          VectorExtractor.extract(request.method(), request.url(), request.body()).endpoint());
    }
    Set<Endpoint> excludedEndpoints = new LinkedHashSet<>();
    for (CapturedRequest request : filtered.unanswered()) {
      excludedEndpoints.add(
          VectorExtractor.extract(request.method(), request.url(), request.body()).endpoint());
    }
    excludedEndpoints.removeAll(endpoints);
    excludedEndpoints.removeAll(staticEndpoints);
    return new AttackSurface(endpoints, staticEndpoints, excludedEndpoints, vectors);
  }

  public static AttackSurface fromCrawlResult(CrawlResult result) {
    return fromRequests(RequestsFile.requestsOf(result));
  }

  public static AttackSurface fromRequestsFile(Path file) {
    try {
      return fromRequests(RequestsFile.read(file));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  public static AttackSurface fromHar(Path harFile) {
    try {
      return fromRequests(HarReader.read(harFile));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
