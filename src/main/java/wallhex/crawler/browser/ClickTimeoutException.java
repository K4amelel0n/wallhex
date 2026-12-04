package wallhex.crawler.browser;

import java.time.Duration;

public class ClickTimeoutException extends RuntimeException {
  private final String selector;
  private final Duration timeout;

  ClickTimeoutException(String selector, Duration timeout, Throwable cause) {
    super(buildMessage(selector, timeout, cause), cause);
    this.selector = selector;
    this.timeout = timeout;
  }

  private static String buildMessage(String selector, Duration timeout, Throwable cause) {
    String message =
        "Click on locator '%s' did not complete within %d ms"
            .formatted(selector, timeout.toMillis());
    String details = cause == null ? null : cause.getMessage();
    return details == null || details.isBlank() ? message : message + "\n" + details;
  }

  public String selector() {
    return selector;
  }

  public Duration timeout() {
    return timeout;
  }
}
