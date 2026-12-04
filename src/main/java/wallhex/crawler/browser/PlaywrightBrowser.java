package wallhex.crawler.browser;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.TimeoutError;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import wallhex.crawler.model.ActionResult;
import wallhex.crawler.model.BrowserConfig;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.ElementTarget;
import wallhex.crawler.model.FormTarget;

/**
 * A browser session that navigates, observes the DOM and clicks targets, exposing only plain data.
 *
 * <p><b>Threading:</b> an instance is not thread-safe and must be used only from the thread that
 * created it. The constructor creates the Playwright objects ({@code Playwright}, {@code Browser},
 * {@code BrowserContext}, {@code Page}), and Playwright for Java requires every call on them,
 * including {@link #close()}, to come from that same thread. Run one instance per thread instead of
 * sharing one.
 *
 * <p>Playwright also delivers its events (for example {@code onRequest}) only while this thread is
 * inside a Playwright call. That is why the network-quiet wait in {@code NetworkMonitor} waits with
 * {@code Page.waitForTimeout} and not with {@code Thread.sleep}.
 *
 * @see <a href="https://playwright.dev/java/docs/multithreading">Playwright Java:
 *     Multithreading</a>
 */
public class PlaywrightBrowser implements AutoCloseable {

  private final Playwright playwright;
  private final Browser browser;
  private final BrowserContext context;
  private Page page;
  private final BrowserConfig config;
  private final NetworkMonitor networkMonitor;

  private static final List<String> OVERLAY_DISMISS_SELECTORS =
      List.of(".cc-window .cc-dismiss", ".cc-window .cc-btn");
  private static final double OVERLAY_DISMISS_TIMEOUT_MS = 1000;

  private static final JsonMapper MAPPER =
      JsonMapper.builder()
          .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
          .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
          .build();

  public PlaywrightBrowser() {
    this(BrowserConfig.defaults());
  }

  public PlaywrightBrowser(BrowserConfig config) {
    this.config = Objects.requireNonNull(config, "config");
    networkMonitor =
        new NetworkMonitor(
            config.requestResourceTypes(), config.networkWaitCap(), config.waitHosts());

    playwright = Playwright.create();

    try {
      browser = playwright.chromium().launch();
      context = browser.newContext();
      initContext();
      page = context.newPage();

    } catch (RuntimeException e) {
      playwright.close();
      throw e;
    }
  }

  private void initContext() {

    context.addInitScript(JsScript.COMMON.source());
    context.onRequest(networkMonitor::onRequest);
    context.onRequestFinished(networkMonitor::onRequestFinished);
    context.onRequestFailed(networkMonitor::onRequestFailed);
  }

  public ActionResult navigate(String url) {
    networkMonitor.forgetInFlight();
    if (isSameDocument(page.url(), url)) {
      page.navigate("about:blank");
    }
    ActionResult result =
        new ActionResult(networkMonitor.captureRequests(page, () -> page.navigate(url)));
    page.keyboard().press("Escape");
    dismissOverlays();
    return result;
  }

  private void dismissOverlays() {
    for (String selector : OVERLAY_DISMISS_SELECTORS) {
      try {
        Locator control = page.locator(selector).first();
        if (control.isVisible()) {
          control.click(new Locator.ClickOptions().setTimeout(OVERLAY_DISMISS_TIMEOUT_MS));
        }
      } catch (PlaywrightException ignored) {
      }
    }
  }

  private static boolean isSameDocument(String currentUrl, String targetUrl) {
    return withoutFragment(currentUrl).equals(withoutFragment(targetUrl));
  }

  private static String withoutFragment(String url) {
    int hash = url.indexOf('#');
    return hash < 0 ? url : url.substring(0, hash);
  }

  public BrowserObservation observe() {

    return new BrowserObservation(page.url(), page.content(), findClickableElements());
  }

  @SuppressWarnings("unchecked")
  public List<FormTarget> discoverForms() {
    List<Map<String, Object>> result =
        (List<Map<String, Object>>)
            page.locator("form").evaluateAll(JsScript.DISCOVER_FORMS.source());
    return result.stream().map(raw -> MAPPER.convertValue(raw, FormTarget.class)).toList();
  }

  public ActionResult click(ElementTarget target) {
    String selector = target.selector();
    if (selector == null || selector.isEmpty())
      throw new IllegalArgumentException("selector must not be blank");
    Locator locator = page.locator(target.selector());
    requireSingleMatch(locator, target.selector());
    requireVisibleAndEnabled(locator, target.selector());

    List<ObservedElement> discoverResult = discover(locator);

    if (discoverResult.isEmpty()) {
      // The element changed between the guards and discover (removed, hidden or disabled).
      // Re-run the guards so the precise reason is reported; NOT_FOUND if the state flipped back.
      requireSingleMatch(locator, target.selector());
      requireVisibleAndEnabled(locator, target.selector());
      throw TargetNotClickableException.notFound(target.selector());
    }

    ObservedElement observedElement = discoverResult.getFirst();
    String actual = observedElement.accessibleName();
    requireTextMatches(actual, target.expectedText());

    return new ActionResult(
        networkMonitor.captureRequests(page, () -> clickWithTimeout(locator, selector)));
  }

  private void clickWithTimeout(Locator locator, String selector) {
    Duration timeout = config.clickTimeout();
    try {
      locator.click(new Locator.ClickOptions().setTimeout(timeout.toMillis()));
    } catch (TimeoutError e) {
      throw new ClickTimeoutException(selector, timeout, e);
    }
  }

  private List<ElementTarget> findClickableElements() {

    Locator locator = page.locator(String.join(", ", config.clickableSelectors()));

    String pageUrl = page.url();

    List<ObservedElement> result = discover(locator);

    return result.stream()
        .filter(element -> element.locator() != null)
        .map(
            element ->
                new ElementTarget(
                    element.locator(),
                    ElementIdentity.identityKey(pageUrl, element),
                    element.accessibleName(),
                    element.href()))
        .toList();
  }

  @SuppressWarnings("unchecked")
  private List<ObservedElement> discover(Locator locator) {

    List<Map<String, Object>> result =
        (List<Map<String, Object>>) locator.evaluateAll(JsScript.DISCOVER.source());

    return result.stream().map(PlaywrightBrowser::toObservedElement).toList();
  }

  private void requireSingleMatch(Locator locator, String selector) {
    int matchCount = locator.count();
    if (matchCount == 0) throw TargetNotClickableException.notFound(selector);
    if (matchCount > 1) throw TargetNotClickableException.ambiguous(selector, matchCount);
  }

  private void requireVisibleAndEnabled(Locator locator, String selector) {
    if (!evaluateCheck(locator, "isVisible"))
      throw TargetNotClickableException.notVisible(selector);
    if (!evaluateCheck(locator, "isEnabled")) throw TargetNotClickableException.disabled(selector);
  }

  private boolean evaluateCheck(Locator locator, String checkName) {
    Object result = locator.evaluate("(el, name) => document._wallhex[name](el)", checkName);
    return Boolean.TRUE.equals(result);
  }

  private void requireTextMatches(String actual, String expected) {
    if (!Objects.equals(
        ElementIdentity.normalizeName(actual), ElementIdentity.normalizeName(expected)))
      throw TargetNotClickableException.textMismatch(actual, expected);
  }

  private static ObservedElement toObservedElement(Map<String, Object> raw) {
    return MAPPER.convertValue(raw, ObservedElement.class);
  }

  @Override
  public void close() {
    try {
      if (!context.isClosed()) context.close();
    } finally {
      try {
        if (browser.isConnected()) browser.close();
      } finally {
        playwright.close();
      }
    }
  }
}
