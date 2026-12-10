package wallhex.crawler.capture;

import wallhex.crawler.task.CrawlTask;

public record TaskRequest(CrawlTask task, CapturedRequest request) {

  public TaskRequest {
    if (task == null) {
      throw new IllegalArgumentException("task must not be null");
    }
    if (request == null) {
      throw new IllegalArgumentException("request must not be null");
    }
  }
}
