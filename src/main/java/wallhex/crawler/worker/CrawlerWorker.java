package wallhex.crawler.worker;

import com.microsoft.playwright.PlaywrightException;
import java.util.Optional;
import wallhex.crawler.browser.ClickTimeoutException;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.browser.TargetNotClickableException;
import wallhex.crawler.graph.ReplayPlan;
import wallhex.crawler.graph.StateFingerprint;
import wallhex.crawler.model.ActionResult;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ElementTarget;
import wallhex.crawler.model.ErrorKind;
import wallhex.crawler.model.ExecutionError;
import wallhex.crawler.model.ExecutionResult;

public class CrawlerWorker implements TaskExecutor, AutoCloseable {

  private final PlaywrightBrowser browser;

  private StateFingerprint currentState;

  public CrawlerWorker(PlaywrightBrowser browser) {
    if (browser == null) {
      throw new IllegalArgumentException("browser must not be null");
    }
    this.browser = browser;
  }

  @Override
  public BrowserObservation open(String url) {
    browser.navigate(url);
    BrowserObservation observation = browser.observe();
    currentState = new StateFingerprint(observation);
    return observation;
  }

  @Override
  public ExecutionResult execute(CrawlTask task, ReplayPlan plan) {
    try {
      if (task.sourceState().equals(currentState)) {
        try {
          return clickTarget(task, true);
        } catch (TargetNotClickableException | ClickTimeoutException e) {
          currentState = null;
        }
      }

      Optional<ExecutionError> reachError = reach(task, plan);
      if (reachError.isPresent()) {
        currentState = null;
        return new ExecutionResult.Failure(reachError.get());
      }

      return clickTarget(task, false);
    } catch (TargetNotClickableException e) {
      return failure(task, ErrorKind.TARGET_NOT_CLICKABLE, e);
    } catch (ClickTimeoutException e) {
      return failure(task, ErrorKind.CLICK_TIMEOUT, e);
    } catch (PlaywrightException e) {
      return failure(task, ErrorKind.UNEXPECTED_BROWSER_ERROR, e);
    }
  }

  private ExecutionResult clickTarget(CrawlTask task, boolean reachedWithoutReload) {
    ActionResult actionResult = browser.click(task.action());
    BrowserObservation observation = browser.observe();
    currentState = new StateFingerprint(observation);
    return new ExecutionResult.Success(observation, actionResult, reachedWithoutReload);
  }

  private Optional<ExecutionError> reach(CrawlTask task, ReplayPlan plan) {
    browser.navigate(plan.startUrl());
    currentState = new StateFingerprint(browser.observe());

    if (!currentState.equals(plan.startState())) {
      return Optional.of(
          new ExecutionError(
              task,
              ErrorKind.ENTRY_NOT_ADDRESSABLE,
              "Loading " + plan.startUrl() + " did not reproduce the expected entry state"));
    }

    for (ElementTarget action : plan.actions()) {
      browser.click(action);
    }

    if (!plan.actions().isEmpty()) {
      currentState = new StateFingerprint(browser.observe());
    }

    if (!currentState.equals(task.sourceState())) {
      return Optional.of(
          new ExecutionError(
              task,
              ErrorKind.SOURCE_STATE_MISMATCH,
              "After replay the browser is at "
                  + currentState.url()
                  + ", not in the source state"));
    }
    return Optional.empty();
  }

  private ExecutionResult failure(CrawlTask task, ErrorKind kind, Exception cause) {
    currentState = null;
    String message = cause.getMessage();
    if (message == null || message.isBlank()) {
      message = cause.getClass().getSimpleName();
    }
    return new ExecutionResult.Failure(new ExecutionError(task, kind, message));
  }

  @Override
  public void close() {
    browser.close();
  }
}
