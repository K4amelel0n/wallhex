package wallhex.crawler.task;

import wallhex.crawler.form.FormTarget;

public record TaskForm(CrawlTask task, FormTarget form) {

  public TaskForm {
    if (task == null) {
      throw new IllegalArgumentException("task must not be null");
    }
    if (form == null) {
      throw new IllegalArgumentException("form must not be null");
    }
  }
}
