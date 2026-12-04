package wallhex.crawler.model;

import java.util.List;
import wallhex.crawler.graph.ClientGraph;

public record CrawlResult(
    ClientGraph graph,
    List<TaskRequest> requests,
    List<PageRequest> pageRequests,
    CrawlCounters counters) {

  public CrawlResult {
    if (graph == null) {
      throw new IllegalArgumentException("graph must not be null");
    }
    if (counters == null) {
      throw new IllegalArgumentException("counters must not be null");
    }
    requests = List.copyOf(requests);
    pageRequests = List.copyOf(pageRequests);
  }
}
