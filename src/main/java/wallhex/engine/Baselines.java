package wallhex.engine;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Http;
import wallhex.engine.http.Mutation;
import wallhex.engine.model.Representatives;
import wallhex.engine.model.Sample;

public final class Baselines {

  private static final Logger log = LoggerFactory.getLogger(Baselines.class);

  private final List<CapturedRequest> endpointRequests;
  private final Map<CapturedRequest, Exchange> exchanges;

  private Baselines(
      List<CapturedRequest> endpointRequests, Map<CapturedRequest, Exchange> exchanges) {
    this.endpointRequests = List.copyOf(endpointRequests);
    this.exchanges = Map.copyOf(exchanges);
  }

  public static Baselines collect(Representatives representatives, Http http)
      throws InterruptedException {
    Set<CapturedRequest> requests = new LinkedHashSet<>(representatives.requests());
    representatives.insertionPoints().forEach(point -> requests.add(point.request()));

    Map<CapturedRequest, Exchange> exchanges = new LinkedHashMap<>();
    for (CapturedRequest request : requests) {
      try {
        exchanges.put(request, http.send(request, Mutation.none()));
      } catch (IOException e) {
        log.warn("Baseline failed for {} {}: {}", request.method(), request.url(), e.toString());
      }
    }
    return new Baselines(representatives.requests(), exchanges);
  }

  public List<Sample> samples() {
    return endpointRequests.stream().flatMap(request -> sampleFor(request).stream()).toList();
  }

  public Optional<Sample> sampleFor(CapturedRequest request) {
    return Optional.ofNullable(exchanges.get(request))
        .map(exchange -> new Sample(request, exchange));
  }
}
