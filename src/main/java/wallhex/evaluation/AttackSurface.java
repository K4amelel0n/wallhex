package wallhex.evaluation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import wallhex.crawler.model.CapturedRequest;
import wallhex.crawler.model.CrawlResult;

public record AttackSurface(Set<Endpoint> endpoints, Set<AttackVector> vectors) {

  public AttackSurface {
    if (endpoints == null) {
      throw new IllegalArgumentException("endpoints must not be null");
    }
    if (vectors == null) {
      throw new IllegalArgumentException("vectors must not be null");
    }
    endpoints = Set.copyOf(endpoints);
    vectors = Set.copyOf(vectors);
  }

  public static AttackSurface fromRequests(List<CapturedRequest> requests) {
    Set<Endpoint> endpoints = new LinkedHashSet<>();
    Set<AttackVector> vectors = new LinkedHashSet<>();
    for (CapturedRequest request : requests) {
      ExtractedRequest extracted =
          VectorExtractor.extract(request.method(), request.url(), request.body());
      endpoints.add(extracted.endpoint());
      vectors.addAll(extracted.vectors());
    }
    return new AttackSurface(endpoints, vectors);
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
