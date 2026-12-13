package wallhex.auth;

public record SessionCookie(String name, String value, String domain, String path) {

  public SessionCookie {
    if (name == null || name.isEmpty()) {
      throw new IllegalArgumentException("name must not be empty");
    }
    if (value == null) {
      throw new IllegalArgumentException("value must not be null");
    }
  }
}
