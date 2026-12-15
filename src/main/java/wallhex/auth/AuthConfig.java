package wallhex.auth;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public record AuthConfig(
    String loginUrl,
    String loggedInIndicator,
    String usernameSelector,
    String passwordSelector,
    String submitSelector,
    String crawlAs,
    List<Account> accounts) {

  public static final String DEFAULT_USERNAME_SELECTOR = "input[type=email], input[type=text]";
  public static final String DEFAULT_PASSWORD_SELECTOR = "input[type=password]";
  public static final String DEFAULT_SUBMIT_SELECTOR = "button[type=submit], input[type=submit]";

  public AuthConfig {
    requireText(loginUrl, "loginUrl");
    requireText(loggedInIndicator, "loggedInIndicator");
    requireText(usernameSelector, "usernameSelector");
    requireText(passwordSelector, "passwordSelector");
    requireText(submitSelector, "submitSelector");
    requireText(crawlAs, "crawlAs");
    if (accounts == null || accounts.isEmpty()) {
      throw new IllegalArgumentException("accounts must not be empty");
    }
    accounts = List.copyOf(accounts);

    Set<String> ids = new HashSet<>();
    for (Account account : accounts) {
      if (!ids.add(account.id())) {
        throw new IllegalArgumentException("duplicate account id: " + account.id());
      }
    }
    if (!ids.contains(crawlAs)) {
      throw new IllegalArgumentException("crawlAs names no account: " + crawlAs);
    }
  }

  public Account crawlAccount() {
    return accounts.stream()
        .filter(account -> account.id().equals(crawlAs))
        .findFirst()
        .orElseThrow();
  }

  public Optional<Account> otherAccount() {
    return accounts.stream().filter(account -> !account.id().equals(crawlAs)).findFirst();
  }

  private static void requireText(String value, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
  }
}
