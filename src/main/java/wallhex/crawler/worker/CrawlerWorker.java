package wallhex.crawler.worker;

import com.microsoft.playwright.PlaywrightException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import wallhex.crawler.browser.ClickTimeoutException;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.browser.TargetNotClickableException;
import wallhex.crawler.event.CrawlEvent;
import wallhex.crawler.event.CrawlListener;
import wallhex.crawler.graph.ReplayPath;
import wallhex.crawler.model.ActionResult;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ElementTarget;
import wallhex.crawler.model.ErrorKind;
import wallhex.crawler.model.ExecutionError;
import wallhex.crawler.model.FormTarget;
import wallhex.crawler.util.UrlNormalizer;

public class CrawlerWorker implements TaskExecutor, AutoCloseable {

  private final PlaywrightBrowser browser;

  private String lastObservedUrl;
  private boolean pageDirty;

  public CrawlerWorker(PlaywrightBrowser browser) {
    if (browser == null) {
      throw new IllegalArgumentException("browser must not be null");
    }
    this.browser = browser;
  }

  @Override
  public BrowserObservation open(String url, CrawlListener listener) {
    ActionResult loaded = browser.navigate(url);
    BrowserObservation observation = browser.observe();
    lastObservedUrl = observation.url();
    pageDirty = false;
    listener.onEvent(new CrawlEvent.PageRequestsCaptured(observation.url(), loaded.requests()));
    emitPageForms(observation.url(), browser.discoverForms(), listener);
    return observation;
  }

  @Override
  public void execute(CrawlTask task, ReplayPath path, CrawlListener listener) {
    boolean reload = needsReload(path);
    if (reload) {
      ActionResult loaded;
      try {
        loaded = browser.navigate(path.startUrl());
      } catch (RuntimeException e) {
        fail(task, ErrorKind.UNEXPECTED_BROWSER_ERROR, e, listener);
        return;
      }
      listener.onEvent(new CrawlEvent.PageRequestsCaptured(path.startUrl(), loaded.requests()));
      try {
        for (ElementTarget action : path.actions()) {
          browser.click(action);
        }
      } catch (RuntimeException e) {
        fail(task, ErrorKind.PREREQUISITE_FAILED, e, listener);
        return;
      }
      pageDirty = !path.actions().isEmpty();
    }
    boolean reachedWithoutReload = !reload;

    try {
      BrowserObservation beforeClick = browser.observe();
      Set<String> before = identityKeys(beforeClick.interactionCandidates());
      Set<FormTarget> formsBefore = new HashSet<>(browser.discoverForms());

      ActionResult result = browser.click(task.action());
      listener.onEvent(new CrawlEvent.RequestsCaptured(task, result.requests()));
      BrowserObservation after = browser.observe();
      List<FormTarget> formsAfter = browser.discoverForms();

      if (!sameUrl(after.url(), beforeClick.url())) {
        listener.onEvent(new CrawlEvent.NavigationOccurred(task, beforeClick.url(), after.url()));
        listener.onEvent(new CrawlEvent.PageObserved(after.url(), after.interactionCandidates()));
        emitPageForms(after.url(), formsAfter, listener);
        pageDirty = true;
      } else {
        List<ElementTarget> revealed =
            after.interactionCandidates().stream()
                .filter(candidate -> !before.contains(candidate.identityKey()))
                .toList();
        if (!revealed.isEmpty()) {
          listener.onEvent(new CrawlEvent.ComponentsRevealed(task, after.url(), revealed));
        }
        List<FormTarget> revealedForms =
            formsAfter.stream().filter(form -> !formsBefore.contains(form)).toList();
        if (!revealedForms.isEmpty()) {
          listener.onEvent(new CrawlEvent.FormsDiscovered(task, revealedForms));
        }
        if (!identityKeys(after.interactionCandidates()).equals(before)) {
          pageDirty = true;
        }
      }
      lastObservedUrl = after.url();
      listener.onEvent(new CrawlEvent.TaskFinished(task, reachedWithoutReload));
    } catch (TargetNotClickableException e) {
      fail(task, ErrorKind.TARGET_NOT_CLICKABLE, e, listener);
    } catch (ClickTimeoutException e) {
      fail(task, ErrorKind.CLICK_TIMEOUT, e, listener);
    } catch (PlaywrightException e) {
      fail(task, ErrorKind.UNEXPECTED_BROWSER_ERROR, e, listener);
    }
  }

  private static void emitPageForms(
      String pageUrl, List<FormTarget> forms, CrawlListener listener) {
    if (!forms.isEmpty()) {
      listener.onEvent(new CrawlEvent.PageFormsDiscovered(pageUrl, forms));
    }
  }

  private boolean needsReload(ReplayPath path) {
    return pageDirty || !path.actions().isEmpty() || !sameUrl(lastObservedUrl, path.startUrl());
  }

  private static boolean sameUrl(String a, String b) {
    return a != null && UrlNormalizer.normalizeUrl(a).equals(UrlNormalizer.normalizeUrl(b));
  }

  private static Set<String> identityKeys(List<ElementTarget> targets) {
    return targets.stream().map(ElementTarget::identityKey).collect(Collectors.toSet());
  }

  private void fail(CrawlTask task, ErrorKind kind, Exception cause, CrawlListener listener) {
    pageDirty = true;
    lastObservedUrl = null;
    String message = cause.getMessage();
    if (message == null || message.isBlank()) {
      message = cause.getClass().getSimpleName();
    }
    listener.onEvent(new CrawlEvent.TaskFailed(task, new ExecutionError(task, kind, message)));
  }

  @Override
  public void close() {
    browser.close();
  }
}
