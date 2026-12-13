package wallhex.crawler.result;

import java.time.Duration;
import java.util.List;
import wallhex.crawler.capture.PageRequest;
import wallhex.crawler.capture.TaskRequest;
import wallhex.crawler.form.PageForm;
import wallhex.crawler.graph.ClientGraph;
import wallhex.crawler.task.TaskForm;

public record CrawlResult(
    ClientGraph graph,
    List<TaskRequest> requests,
    List<PageRequest> pageRequests,
    List<TaskForm> forms,
    List<PageForm> pageForms,
    CrawlCounters counters,
    List<ExecutionError> failures,
    Duration duration) {

  public CrawlResult {
    if (graph == null) {
      throw new IllegalArgumentException("graph must not be null");
    }
    if (counters == null) {
      throw new IllegalArgumentException("counters must not be null");
    }
    if (duration == null) {
      throw new IllegalArgumentException("duration must not be null");
    }
    requests = List.copyOf(requests);
    pageRequests = List.copyOf(pageRequests);
    forms = List.copyOf(forms);
    pageForms = List.copyOf(pageForms);
    failures = List.copyOf(failures);
  }
}
