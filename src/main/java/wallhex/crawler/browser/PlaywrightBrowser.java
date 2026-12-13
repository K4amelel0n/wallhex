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
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import wallhex.auth.Session;
import wallhex.crawler.capture.ActionResult;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.capture.ClickEffect;
import wallhex.crawler.capture.ClickOutcome;
import wallhex.crawler.config.BrowserConfig;
import wallhex.crawler.form.FormField;
import wallhex.crawler.form.FormTarget;
import wallhex.crawler.form.SubmitControl;
import wallhex.crawler.util.UrlNormalizer;

public class PlaywrightBrowser implements AutoCloseable {

  private final Playwright playwright;
  private final Browser browser;
  private final BrowserContext context;
  private Page page;
  private final BrowserConfig config;
  private final NetworkMonitor networkMonitor;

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
    this(config, Optional.empty());
  }

  public PlaywrightBrowser(BrowserConfig config, Optional<Session> session) {
    this.config = Objects.requireNonNull(config, "config");
    Objects.requireNonNull(session, "session");
    networkMonitor = new NetworkMonitor(config.networkWaitCap(), config.waitHosts());

    playwright = Playwright.create();

    try {
      browser = playwright.chromium().launch();
      Browser.NewContextOptions options = new Browser.NewContextOptions();
      session.ifPresent(value -> options.setStorageState(value.storageState()));
      context = browser.newContext(options);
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
    for (String selector : config.overlayDismissSelectors()) {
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

  Page page() {
    return page;
  }

  public BrowserObservation observe() {

    return new BrowserObservation(page.url(), findClickableElements());
  }

  @SuppressWarnings("unchecked")
  public List<FormTarget> discoverForms() {
    List<Map<String, Object>> result =
        (List<Map<String, Object>>)
            page.locator("form").evaluateAll(JsScript.DISCOVER_FORMS.source());
    return result.stream().map(raw -> MAPPER.convertValue(raw, FormTarget.class)).toList();
  }

  public ClickOutcome click(ElementTarget target) {
    String selector = target.selector();
    if (selector == null || selector.isEmpty())
      throw new IllegalArgumentException("selector must not be blank");
    Locator locator = page.locator(target.selector());
    verifyTarget(locator, target);

    BrowserObservation before = observe();
    List<CapturedRequest> requests =
        networkMonitor.captureRequests(page, () -> clickWithTimeout(locator, selector));
    BrowserObservation after = observe();

    return new ClickOutcome(requests, before, after, classify(before, after, requests));
  }

  public ClickOutcome submit(FormTarget form, Map<String, String> values) {
    String selector = form.selector();
    if (selector == null || selector.isEmpty())
      throw new IllegalArgumentException("form selector must not be blank");
    Locator formLocator = page.locator(selector);
    requireSingleMatch(formLocator, selector);

    BrowserObservation before = observe();
    for (FormField field : form.fields()) {
      String value = values.get(field.name());
      if (value != null) {
        fillField(formLocator, selector, field, value);
      }
    }
    List<CapturedRequest> requests =
        networkMonitor.captureRequests(page, () -> sendForm(formLocator, form.submit()));
    BrowserObservation after = observe();

    return new ClickOutcome(requests, before, after, classify(before, after, requests));
  }

  private void fillField(Locator formLocator, String formSelector, FormField field, String value) {
    String name = "[name=" + quoted(field.name()) + "]";
    try {
      switch (field.type()) {
        case "hidden" -> {}
        case "select" -> {
          Locator select = formLocator.locator("select" + name);
          if (select.count() == 1) select.selectOption(value, selectOptions());
        }
        case "radio", "checkbox" -> {
          Locator group = formLocator.locator(name);
          Locator option =
              group.count() > 1 ? group.and(page.locator("[value=" + quoted(value) + "]")) : group;
          if (option.count() == 1) option.check(checkOptions());
        }
        default -> {
          Locator input = formLocator.locator(name);
          if (input.count() == 1) input.fill(value, fillOptions());
        }
      }
    } catch (TimeoutError e) {
      throw new ClickTimeoutException(formSelector, config.clickTimeout(), e);
    }
  }

  private void sendForm(Locator formLocator, SubmitControl submit) {
    if (submit == null) {
      requestSubmit(formLocator);
      return;
    }
    Locator button = page.locator(submit.selector());
    requireSingleMatch(button, submit.selector());
    if (button.isEnabled()) {
      clickWithTimeout(button, submit.selector());
    } else {
      requestSubmit(formLocator);
    }
  }

  private static void requestSubmit(Locator formLocator) {
    formLocator.evaluate("form => form.requestSubmit()");
  }

  private Locator.SelectOptionOptions selectOptions() {
    return new Locator.SelectOptionOptions().setTimeout(config.clickTimeout().toMillis());
  }

  private Locator.CheckOptions checkOptions() {
    return new Locator.CheckOptions().setTimeout(config.clickTimeout().toMillis());
  }

  private Locator.FillOptions fillOptions() {
    return new Locator.FillOptions().setTimeout(config.clickTimeout().toMillis());
  }

  private static String quoted(String value) {
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
  }

  private static ClickEffect classify(
      BrowserObservation before, BrowserObservation after, List<CapturedRequest> requests) {
    if (!UrlNormalizer.normalizeUrl(before.url()).equals(UrlNormalizer.normalizeUrl(after.url()))) {
      return ClickEffect.NAVIGATION;
    }
    if (!identityKeys(before).equals(identityKeys(after))) {
      return ClickEffect.DOM_CHANGED;
    }
    return requests.isEmpty() ? ClickEffect.NO_EFFECT : ClickEffect.REQUESTS_ONLY;
  }

  private static Set<String> identityKeys(BrowserObservation observation) {
    return observation.interactionCandidates().stream()
        .map(ElementTarget::identityKey)
        .collect(Collectors.toSet());
  }

  public void replayClick(ElementTarget target) {
    String selector = target.selector();
    if (selector == null || selector.isEmpty())
      throw new IllegalArgumentException("selector must not be blank");
    Locator locator = page.locator(selector);
    waitForVisible(locator, selector);
    verifyTarget(locator, target);
    clickWithTimeout(locator, selector);
  }

  private void waitForVisible(Locator locator, String selector) {
    Duration timeout = config.clickTimeout();
    try {
      locator.first().waitFor(new Locator.WaitForOptions().setTimeout(timeout.toMillis()));
    } catch (TimeoutError e) {
      throw new ClickTimeoutException(selector, timeout, e);
    }
  }

  private void verifyTarget(Locator locator, ElementTarget target) {
    requireSingleMatch(locator, target.selector());
    requireVisibleAndEnabled(locator, target.selector());

    List<ObservedElement> discoverResult = discover(locator);

    if (discoverResult.isEmpty()) {
      requireSingleMatch(locator, target.selector());
      requireVisibleAndEnabled(locator, target.selector());
      throw TargetNotClickableException.notFound(target.selector());
    }

    requireTextMatches(discoverResult.getFirst().accessibleName(), target.expectedText());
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

    List<ObservedElement> result = discover(locator);

    return result.stream()
        .filter(element -> element.locator() != null)
        .map(
            element ->
                new ElementTarget(
                    element.locator(),
                    ElementIdentity.identityKey(element),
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
