package wallhex.engine.http;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record Exchange(Exchange.Request request, Exchange.Response response, Duration elapsed) {

  public Exchange {
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(response, "response");
    Objects.requireNonNull(elapsed, "elapsed");
  }

  public record Request(String method, URI uri, Map<String, String> headers, String body) {

    public Request {
      Objects.requireNonNull(method, "method");
      Objects.requireNonNull(uri, "uri");
      headers = headers == null ? Map.of() : Map.copyOf(headers);
    }
  }

  public record Response(int status, Map<String, List<String>> headers, String body) {

    public Response {
      headers = headers == null ? Map.of() : Map.copyOf(headers);
      body = body == null ? "" : body;
    }
  }
}
