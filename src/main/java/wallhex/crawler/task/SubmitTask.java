package wallhex.crawler.task;

import wallhex.crawler.form.FormIdentity;
import wallhex.crawler.form.FormTarget;

public record SubmitTask(String pageUrl, FormTarget form, ClickTask revealedBy, int depth)
    implements CrawlTask {

  public SubmitTask {
    if (pageUrl == null || pageUrl.isBlank()) {
      throw new IllegalArgumentException("pageUrl must not be blank");
    }
    if (form == null) {
      throw new IllegalArgumentException("form must not be null");
    }
    if (form.selector() == null) {
      throw new IllegalArgumentException("form must have a selector");
    }
  }

  @Override
  public TaskKey key() {
    return new TaskKey(TaskKind.SUBMIT, FormIdentity.identityKey(form));
  }
}
