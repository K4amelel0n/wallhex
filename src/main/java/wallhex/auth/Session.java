package wallhex.auth;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

public record Session(
    String storageState, List<SessionCookie> cookies, Optional<String> authorization) {

  public Session {
    Objects.requireNonNull(storageState, "storageState");
    cookies = cookies == null ? List.of() : List.copyOf(cookies);
    Objects.requireNonNull(authorization, "authorization");
  }

  public static Session anonymous() {
    return new Session("{}", List.of(), Optional.empty());
  }

  public Map<String, String> httpHeaders() {
    Map<String, String> headers = new LinkedHashMap<>();
    if (!cookies.isEmpty()) {
      headers.put(
          "cookie",
          cookies.stream()
              .map(cookie -> cookie.name() + "=" + cookie.value())
              .collect(Collectors.joining("; ")));
    }
    authorization.ifPresent(value -> headers.put("authorization", value));
    return Map.copyOf(headers);
  }
}
