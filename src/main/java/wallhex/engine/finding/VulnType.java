package wallhex.engine.finding;

import java.util.List;

public enum VulnType {
  SQL_INJECTION(
      "SQL injection",
      89,
      OwaspCategory.A05,
      Severity.HIGH,
      "Use parameterized queries or prepared statements and never build SQL from user input."),
  REFLECTED_XSS(
      "Reflected cross-site scripting",
      79,
      OwaspCategory.A05,
      Severity.HIGH,
      "Encode output for its HTML context and set a Content-Security-Policy."),
  MISSING_SECURITY_HEADERS(
      "Missing security headers",
      693,
      OwaspCategory.A02,
      Severity.LOW,
      "Send Content-Security-Policy, X-Content-Type-Options: nosniff and X-Frame-Options or"
          + " frame-ancestors on every response."),
  CORS_MISCONFIGURATION(
      "CORS misconfiguration",
      942,
      OwaspCategory.A02,
      Severity.MEDIUM,
      "Allow only an explicit list of trusted origins in Access-Control-Allow-Origin; do not"
          + " send a wildcard or reflect the request Origin on responses with private data."),
  CORS_MISCONFIGURATION_WITH_CREDENTIALS(
      "CORS misconfiguration with credentials",
      942,
      OwaspCategory.A02,
      Severity.HIGH,
      "Allow only an explicit list of trusted origins and never reflect the request Origin or"
          + " allow null together with Access-Control-Allow-Credentials: true."),
  DIRECTORY_LISTING(
      "Directory listing",
      548,
      OwaspCategory.A01,
      Severity.MEDIUM,
      "Disable directory listing in the web server configuration."),
  VERBOSE_ERROR(
      "Verbose error message",
      209,
      OwaspCategory.A10,
      Severity.LOW,
      "Return a generic error page and log the details on the server only."),
  COOKIE_WITHOUT_SECURE(
      "Cookie without Secure flag",
      614,
      OwaspCategory.A02,
      Severity.LOW,
      "Set the Secure attribute on session and other sensitive cookies."),
  COOKIE_WITHOUT_HTTPONLY(
      "Cookie without HttpOnly flag",
      1004,
      OwaspCategory.A02,
      Severity.LOW,
      "Set the HttpOnly attribute on session and other sensitive cookies."),
  COOKIE_WITHOUT_SAMESITE(
      "Cookie without SameSite attribute",
      1275,
      OwaspCategory.A01,
      Severity.LOW,
      "Set SameSite=Lax or SameSite=Strict on session and other sensitive cookies."),
  MISSING_HSTS(
      "Missing Strict-Transport-Security header",
      319,
      OwaspCategory.A04,
      Severity.LOW,
      "Serve the site over HTTPS only and send Strict-Transport-Security with a long max-age."),
  OPEN_REDIRECT(
      "Open redirect",
      601,
      OwaspCategory.A01,
      Severity.MEDIUM,
      "Redirect only to relative paths or to an allow list of trusted destinations."),
  SSRF(
      "Server-side request forgery",
      918,
      OwaspCategory.A01,
      Severity.HIGH,
      "Validate server-side fetch targets against an allow list and block internal addresses."),
  IDOR(
      "Insecure direct object reference",
      639,
      OwaspCategory.A01,
      Severity.HIGH,
      "Check on the server that the current user may access the requested object."),
  SESSION_FIXATION(
      "Session fixation",
      384,
      OwaspCategory.A07,
      Severity.MEDIUM,
      "Issue a new session identifier after login and invalidate the old one."),
  INSUFFICIENT_SESSION_EXPIRATION(
      "Insufficient session expiration",
      613,
      OwaspCategory.A07,
      Severity.MEDIUM,
      "Invalidate the session on the server at logout and after an idle timeout."),
  MISSING_LOGIN_RATE_LIMIT(
      "Missing login rate limit",
      307,
      OwaspCategory.A07,
      Severity.MEDIUM,
      "Limit failed login attempts per account and per client, for example with a delay or"
          + " lockout.");

  private final String title;
  private final int cwe;
  private final OwaspCategory category;
  private final Severity severity;
  private final String remediation;

  VulnType(String title, int cwe, OwaspCategory category, Severity severity, String remediation) {
    this.title = title;
    this.cwe = cwe;
    this.category = category;
    this.severity = severity;
    this.remediation = remediation;
  }

  public String title() {
    return title;
  }

  public int cwe() {
    return cwe;
  }

  public OwaspCategory category() {
    return category;
  }

  public Severity severity() {
    return severity;
  }

  public String remediation() {
    return remediation;
  }

  public List<String> references() {
    return List.of("https://cwe.mitre.org/data/definitions/" + cwe + ".html", category.url());
  }
}
