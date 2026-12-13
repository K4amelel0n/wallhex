package wallhex.crawler.result;

public enum ErrorKind {
  TARGET_NOT_CLICKABLE,
  CLICK_TIMEOUT,
  PREREQUISITE_FAILED,
  UNEXPECTED_BROWSER_ERROR,
  NO_OUTCOME
}
