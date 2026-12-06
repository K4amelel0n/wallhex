package wallhex.crawler.worker;

import com.microsoft.playwright.PlaywrightException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import wallhex.crawler.browser.ClickTimeoutException;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.browser.TargetNotClickableException;
import wallhex.crawler.event.CrawlEvent;
import wallhex.crawler.event.CrawlListener;
import wallhex.crawler.form.FormValueGenerator;
import wallhex.crawler.graph.ReplayPath;
import wallhex.crawler.model.ActionResult;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.ClickEffect;
import wallhex.crawler.model.ClickOutcome;
import wallhex.crawler.model.ClickTask;
import wallhex.crawler.model.CrawlState;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ElementTarget;
import wallhex.crawler.model.ErrorKind;
import wallhex.crawler.model.ExecutionError;
import wallhex.crawler.model.FormTarget;
import wallhex.crawler.model.SubmitTask;
import wallhex.crawler.util.UrlNormalizer;

public class CrawlerWorker implements TaskExecutor, AutoCloseable {

  private final PlaywrightBrowser browser;

  private CrawlState state;

  private record Plan(boolean reload, List<ElementTarget> replay) {

    static Plan clickNow() {
      return new Plan(false, List.of());
    }

    static Plan replay(List<ElementTarget> actions) {
      return new Plan(false, actions);
    }

    static Plan reload(List<ElementTarget> actions) {
      return new Plan(true, actions);
    }
  }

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
    state =
        new CrawlState(
            observation.url(), List.of(), identityKeys(observation.interactionCandidates()));
    listener.onEvent(new CrawlEvent.PageRequestsCaptured(observation.url(), loaded.requests()));
    emitPageForms(observation.url(), browser.discoverForms(), listener);
    return observation;
  }

  @Override
  public void execute(CrawlTask task, ReplayPath path, CrawlListener listener) {
    switch (task) {
      case ClickTask click -> executeClick(click, path, listener);
      case SubmitTask submit -> executeSubmit(submit, path, listener);
    }
  }

  private boolean reach(CrawlTask task, Plan plan, ReplayPath path, CrawlListener listener) {
    if (plan.reload()) {
      ActionResult loaded;
      try {
        loaded = browser.navigate(path.startUrl());
      } catch (RuntimeException e) {
        fail(task, ErrorKind.UNEXPECTED_BROWSER_ERROR, e, listener);
        return false;
      }
      listener.onEvent(new CrawlEvent.PageRequestsCaptured(path.startUrl(), loaded.requests()));
    }
    try {
      for (ElementTarget action : plan.replay()) {
        browser.replayClick(action);
      }
    } catch (RuntimeException e) {
      fail(task, ErrorKind.PREREQUISITE_FAILED, e, listener);
      return false;
    }
    return true;
  }

  private void executeSubmit(SubmitTask task, ReplayPath path, CrawlListener listener) {
    Plan plan = planSubmit(path);
    if (!reach(task, plan, path, listener)) {
      return;
    }
    try {
      ClickOutcome result = browser.submit(task.form(), FormValueGenerator.generate(task.form()));
      listener.onEvent(new CrawlEvent.RequestsCaptured(task, result.requests()));
      if (result.outcome() == ClickEffect.NAVIGATION) {
        BrowserObservation after = result.after();
        listener.onEvent(
            new CrawlEvent.NavigationOccurred(task, result.before().url(), after.url()));
        listener.onEvent(new CrawlEvent.PageObserved(after.url(), after.interactionCandidates()));
        emitPageForms(after.url(), browser.discoverForms(), listener);
        state = new CrawlState(after.url(), List.of(), identityKeys(after.interactionCandidates()));
      } else {
        state = null;
      }
      listener.onEvent(new CrawlEvent.TaskFinished(task, !plan.reload()));
    } catch (TargetNotClickableException e) {
      fail(task, ErrorKind.TARGET_NOT_CLICKABLE, e, listener);
    } catch (ClickTimeoutException e) {
      fail(task, ErrorKind.CLICK_TIMEOUT, e, listener);
    } catch (PlaywrightException e) {
      fail(task, ErrorKind.UNEXPECTED_BROWSER_ERROR, e, listener);
    }
  }

  private Plan planSubmit(ReplayPath path) {
    if (state == null || !sameUrl(state.url(), path.startUrl())) {
      return Plan.reload(path.actions());
    }
    if (isPrefix(state.path(), path.actions())) {
      return Plan.replay(path.actions().subList(state.path().size(), path.actions().size()));
    }
    return Plan.reload(path.actions());
  }

  private void executeClick(ClickTask task, ReplayPath path, CrawlListener listener) {
    Plan plan = plan(task, path);
    if (!reach(task, plan, path, listener)) {
      return;
    }
    boolean reachedWithoutReload = !plan.reload();
    String baseUrl = plan.reload() || !plan.replay().isEmpty() ? path.startUrl() : state.url();
    List<ElementTarget> basePath =
        plan.reload() || !plan.replay().isEmpty() ? path.actions() : state.path();

    try {
      Set<FormTarget> formsBefore = new HashSet<>(browser.discoverForms());

      ClickOutcome result = browser.click(task.action());
      listener.onEvent(new CrawlEvent.RequestsCaptured(task, result.requests()));
      BrowserObservation beforeClick = result.before();
      BrowserObservation after = result.after();
      List<FormTarget> formsAfter = browser.discoverForms();

      if (result.outcome() == ClickEffect.NAVIGATION) {
        listener.onEvent(new CrawlEvent.NavigationOccurred(task, beforeClick.url(), after.url()));
        listener.onEvent(new CrawlEvent.PageObserved(after.url(), after.interactionCandidates()));
        emitPageForms(after.url(), formsAfter, listener);
      } else {
        if (result.outcome() == ClickEffect.DOM_CHANGED) {
          Set<String> before = identityKeys(beforeClick.interactionCandidates());
          List<ElementTarget> revealed =
              after.interactionCandidates().stream()
                  .filter(candidate -> !before.contains(candidate.identityKey()))
                  .toList();
          if (!revealed.isEmpty()) {
            listener.onEvent(new CrawlEvent.ComponentsRevealed(task, after.url(), revealed));
          }
        }
        List<FormTarget> revealedForms =
            formsAfter.stream().filter(form -> !formsBefore.contains(form)).toList();
        if (!revealedForms.isEmpty()) {
          listener.onEvent(new CrawlEvent.FormsDiscovered(task, revealedForms));
        }
      }
      state = nextState(task, result, baseUrl, basePath);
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

  private Plan plan(ClickTask task, ReplayPath path) {
    if (state == null || !sameUrl(state.url(), path.startUrl())) {
      return Plan.reload(path.actions());
    }
    if (state.visibleKeys().contains(task.action().identityKey())) {
      return Plan.clickNow();
    }
    if (isPrefix(state.path(), path.actions())) {
      return Plan.replay(path.actions().subList(state.path().size(), path.actions().size()));
    }
    return Plan.reload(path.actions());
  }

  private static boolean isPrefix(List<ElementTarget> prefix, List<ElementTarget> actions) {
    if (prefix.size() > actions.size()) {
      return false;
    }
    for (int i = 0; i < prefix.size(); i++) {
      if (!prefix.get(i).identityKey().equals(actions.get(i).identityKey())) {
        return false;
      }
    }
    return true;
  }

  private static CrawlState nextState(
      ClickTask task, ClickOutcome outcome, String baseUrl, List<ElementTarget> basePath) {
    Set<String> visible = identityKeys(outcome.after().interactionCandidates());
    return switch (outcome.outcome()) {
      case NAVIGATION -> new CrawlState(outcome.after().url(), List.of(), visible);
      case DOM_CHANGED -> {
        List<ElementTarget> path = new ArrayList<>(basePath);
        path.add(task.action());
        yield new CrawlState(baseUrl, path, visible);
      }
      case REQUESTS_ONLY, NO_EFFECT -> new CrawlState(baseUrl, basePath, visible);
    };
  }

  private static boolean sameUrl(String a, String b) {
    return a != null && UrlNormalizer.normalizeUrl(a).equals(UrlNormalizer.normalizeUrl(b));
  }

  private static Set<String> identityKeys(List<ElementTarget> targets) {
    return targets.stream().map(ElementTarget::identityKey).collect(Collectors.toSet());
  }

  private void fail(CrawlTask task, ErrorKind kind, Exception cause, CrawlListener listener) {
    state = null;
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
