package wallhex.evaluation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import wallhex.crawler.model.CapturedRequest;
import wallhex.crawler.model.CrawlResult;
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
    return new AttackSurface(endpoints, staticEndpoints, Set.of(), vectors);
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
      List<CapturedRequest> entries = HarReader.read(harFile);
      List<CapturedRequest> answered =
          entries.stream().filter(request -> request.response() != null).toList();
      Set<Endpoint> excluded = new LinkedHashSet<>();
      for (CapturedRequest request : entries) {
        if (request.response() == null) {
          excluded.add(
              VectorExtractor.extract(request.method(), request.url(), request.body()).endpoint());
        }
      }
      AttackSurface surface = fromRequests(answered);
      excluded.removeAll(surface.endpoints());
      excluded.removeAll(surface.staticEndpoints());
      return new AttackSurface(
          surface.endpoints(), surface.staticEndpoints(), excluded, surface.vectors());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
