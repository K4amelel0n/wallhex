package wallhex.auth;

import java.util.List;
import java.util.Objects;
import wallhex.crawler.capture.CapturedRequest;

public record LoginResult(Session session, List<CapturedRequest> loginRequests) {

  public LoginResult {
    Objects.requireNonNull(session, "session");
    loginRequests = loginRequests == null ? List.of() : List.copyOf(loginRequests);
  }
}
