package wallhex.auth;

public class LoginFailedException extends RuntimeException {

  public LoginFailedException(String accountId, String reason, Throwable cause) {
    super("Login as " + accountId + " failed: " + reason, cause);
  }
}
