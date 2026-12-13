package wallhex.auth;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.Cookie;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import wallhex.crawler.browser.PlaywrightRequests;

public final class Authenticator {

  private static final Duration DEFAULT_LOGIN_TIMEOUT = Duration.ofSeconds(15);
  private static final double OVERLAY_DISMISS_TIMEOUT_MS = 1_000;
  private static final Set<String> IGNORED_RESOURCE_TYPES = Set.of("websocket", "eventsource");

  private final AuthConfig config;
  private final List<String> overlayDismissSelectors;
  private final String targetHost;
  private final Duration loginTimeout;

  public Authenticator(AuthConfig config, List<String> overlayDismissSelectors) {
    this(config, overlayDismissSelectors, DEFAULT_LOGIN_TIMEOUT);
  }

  Authenticator(AuthConfig config, List<String> overlayDismissSelectors, Duration loginTimeout) {
    this.config = Objects.requireNonNull(config, "config");
    this.overlayDismissSelectors = List.copyOf(overlayDismissSelectors);
    this.targetHost = URI.create(config.loginUrl()).getHost();
    this.loginTimeout = Objects.requireNonNull(loginTimeout, "loginTimeout");
  }

  public LoginResult login(Account account) {
    try (Playwright playwright = Playwright.create();
        Browser browser = playwright.chromium().launch();
        BrowserContext context = browser.newContext()) {
      AtomicReference<String> authorization = new AtomicReference<>();
      AtomicBoolean capturing = new AtomicBoolean();
      List<SeenRequest> loginRequests = new ArrayList<>();
      context.onRequest(
          request -> {
            if (!isTarget(request.url())) {
              return;
            }
            String value = request.headers().get("authorization");
            if (value != null && authorization.get() == null) {
              authorization.set(value);
            }
            if (capturing.get() && !IGNORED_RESOURCE_TYPES.contains(request.resourceType())) {
              loginRequests.add(new SeenRequest(request, Instant.now()));
            }
          });

      Page page = context.newPage();
      page.setDefaultTimeout(loginTimeout.toMillis());
      fillLoginForm(page, account);
      capturing.set(true);
      submitLoginForm(page, account);
      waitForLoggedInIndicator(page, account);
      waitForNetworkIdle(page);
      capturing.set(false);

      Session session =
          new Session(
              context.storageState(),
              context.cookies(config.loginUrl()).stream()
                  .map(Authenticator::toSessionCookie)
                  .toList(),
              Optional.ofNullable(authorization.get()));
      return new LoginResult(
          session,
          loginRequests.stream()
              .map(seen -> PlaywrightRequests.capture(seen.request(), seen.startedAt()))
              .toList());
    }
  }

  private void fillLoginForm(Page page, Account account) {
    try {
      page.navigate(config.loginUrl());
      waitForNetworkIdle(page);
      page.keyboard().press("Escape");
      dismissOverlays(page);
      page.locator(config.usernameSelector()).first().fill(account.username());
      page.locator(config.passwordSelector()).first().fill(account.password());
    } catch (PlaywrightException e) {
      throw new LoginFailedException(account.id(), "cannot fill the login form", e);
    }
  }

  private void submitLoginForm(Page page, Account account) {
    try {
      page.locator(config.submitSelector()).first().click();
    } catch (PlaywrightException e) {
      throw new LoginFailedException(account.id(), "cannot submit the login form", e);
    }
  }

  private static void waitForNetworkIdle(Page page) {
    try {
      page.waitForLoadState(LoadState.NETWORKIDLE);
    } catch (TimeoutError ignored) {
    }
  }

  private void waitForLoggedInIndicator(Page page, Account account) {
    try {
      page.locator(config.loggedInIndicator())
          .first()
          .waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED));
    } catch (TimeoutError e) {
      throw new LoginFailedException(
          account.id(), "logged-in indicator not found: " + config.loggedInIndicator(), e);
    }
  }

  private void dismissOverlays(Page page) {
    for (String selector : overlayDismissSelectors) {
      try {
        Locator control = page.locator(selector).first();
        if (control.isVisible()) {
          control.click(new Locator.ClickOptions().setTimeout(OVERLAY_DISMISS_TIMEOUT_MS));
        }
      } catch (PlaywrightException ignored) {
      }
    }
  }

  private boolean isTarget(String url) {
    try {
      return targetHost != null && targetHost.equalsIgnoreCase(URI.create(url).getHost());
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  private static SessionCookie toSessionCookie(Cookie cookie) {
    return new SessionCookie(cookie.name, cookie.value, cookie.domain, cookie.path);
  }

  private record SeenRequest(Request request, Instant startedAt) {}
}
