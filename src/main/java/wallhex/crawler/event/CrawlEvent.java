package wallhex.crawler.event;

import java.util.List;
import wallhex.crawler.browser.ElementTarget;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.form.FormTarget;
import wallhex.crawler.result.ExecutionError;
import wallhex.crawler.task.CrawlTask;

public sealed interface CrawlEvent {

  record PageObserved(String url, List<ElementTarget> candidates) implements CrawlEvent {

    public PageObserved {
      requireNotBlank(url, "url");
      candidates = copyOf(candidates, "candidates");
    }
  }

  record ComponentsRevealed(CrawlTask task, String pageUrl, List<ElementTarget> revealed)
      implements CrawlEvent {

    public ComponentsRevealed {
      requireNotNull(task, "task");
      requireNotBlank(pageUrl, "pageUrl");
      revealed = copyOf(revealed, "revealed");
    }
  }

  record NavigationOccurred(CrawlTask task, String fromUrl, String toUrl) implements CrawlEvent {

    public NavigationOccurred {
      requireNotNull(task, "task");
      requireNotBlank(fromUrl, "fromUrl");
      requireNotBlank(toUrl, "toUrl");
    }
  }

  record RequestsCaptured(CrawlTask task, List<CapturedRequest> requests) implements CrawlEvent {

    public RequestsCaptured {
      requireNotNull(task, "task");
      requests = copyOf(requests, "requests");
    }
  }

  record PageRequestsCaptured(String pageUrl, List<CapturedRequest> requests)
      implements CrawlEvent {

    public PageRequestsCaptured {
      requireNotBlank(pageUrl, "pageUrl");
      requests = copyOf(requests, "requests");
    }
  }

  record FormsDiscovered(CrawlTask task, List<FormTarget> forms) implements CrawlEvent {

    public FormsDiscovered {
      requireNotNull(task, "task");
      forms = copyOf(forms, "forms");
    }
  }

  record PageFormsDiscovered(String pageUrl, List<FormTarget> forms) implements CrawlEvent {

    public PageFormsDiscovered {
      requireNotBlank(pageUrl, "pageUrl");
      forms = copyOf(forms, "forms");
    }
  }

  record TaskFinished(CrawlTask task, boolean reachedWithoutReload) implements CrawlEvent {

    public TaskFinished {
      requireNotNull(task, "task");
    }
  }

  record TaskFailed(CrawlTask task, ExecutionError error) implements CrawlEvent {

    public TaskFailed {
      requireNotNull(task, "task");
      requireNotNull(error, "error");
    }
  }

  private static void requireNotNull(Object value, String name) {
    if (value == null) {
      throw new IllegalArgumentException(name + " must not be null");
    }
  }

  private static void requireNotBlank(String value, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
  }

  private static <T> List<T> copyOf(List<T> list, String name) {
    requireNotNull(list, name);
    return List.copyOf(list);
  }
}
