package wallhex.auth;

public record Account(String id, String username, String password) {

  public Account {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("id must not be blank");
    }
    if (username == null || username.isBlank()) {
      throw new IllegalArgumentException("username must not be blank");
    }
    if (password == null || password.isEmpty()) {
      throw new IllegalArgumentException("password must not be empty");
    }
  }

  @Override
  public String toString() {
    return "Account[id=" + id + ", username=" + username + "]";
  }
}
