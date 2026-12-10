package wallhex.crawler.result;

import wallhex.crawler.task.CrawlTask;

public record ExecutionError(CrawlTask task, ErrorKind kind, String message) {

  public ExecutionError {
    if (task == null) {
      throw new IllegalArgumentException("task must not be null");
    }
    if (kind == null) {
      throw new IllegalArgumentException("kind must not be null");
    }
    if (message == null || message.isBlank()) {
      throw new IllegalArgumentException("message must not be blank");
    }
  }
}
