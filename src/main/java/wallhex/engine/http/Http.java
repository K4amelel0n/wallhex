package wallhex.engine.http;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import wallhex.crawler.capture.CapturedRequest;

public final class Http implements AutoCloseable {

  private static final Set<String> SKIPPED_HEADERS =
      Set.of(
          "host",
          "content-length",
          "connection",
          "expect",
          "upgrade",
          "accept-encoding",
          "if-none-match",
          "if-modified-since");
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

  private final HttpClient withoutRedirects = client(HttpClient.Redirect.NEVER);
  private final HttpClient withRedirects = client(HttpClient.Redirect.NORMAL);
  private final long requestLimit;
  private final AtomicLong requestsUsed = new AtomicLong();

  public Http(long requestLimit) {
    if (requestLimit < 0) {
      throw new IllegalArgumentException("requestLimit must not be negative");
    }
    this.requestLimit = requestLimit;
  }

  public Exchange send(CapturedRequest request, Mutation mutation)
      throws IOException, InterruptedException {
    CapturedRequest mutated = MutationApplier.apply(request, mutation);
    Exchange.Request sent = toSent(mutated);
    if (requestsUsed.incrementAndGet() > requestLimit) {
      throw new RequestBudgetExceededException(requestLimit);
    }
    HttpClient client = mutation.followRedirects() ? withRedirects : withoutRedirects;
    long start = System.nanoTime();
    HttpResponse<String> response =
        client.send(toHttpRequest(sent), HttpResponse.BodyHandlers.ofString());
    Duration elapsed = Duration.ofNanos(System.nanoTime() - start);
    return new Exchange(
        sent,
        new Exchange.Response(response.statusCode(), lowercaseNames(response), response.body()),
        elapsed);
  }

  private static Map<String, List<String>> lowercaseNames(HttpResponse<String> response) {
    Map<String, List<String>> headers = new HashMap<>();
    response
        .headers()
        .map()
        .forEach((name, values) -> headers.put(name.toLowerCase(Locale.ROOT), values));
    return headers;
  }

  @Override
  public void close() {
    withoutRedirects.close();
    withRedirects.close();
  }

  private static Exchange.Request toSent(CapturedRequest request) {
    Map<String, String> headers = new HashMap<>();
    request
        .headers()
        .forEach(
            (name, value) -> {
              if (!SKIPPED_HEADERS.contains(name) && !name.startsWith(":")) {
                headers.put(name, value);
              }
            });
    return new Exchange.Request(
        request.method(), URI.create(request.url()), headers, request.body());
  }

  private static HttpRequest toHttpRequest(Exchange.Request sent) {
    HttpRequest.BodyPublisher body =
        sent.body() == null
            ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(sent.body());
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(sent.uri()).timeout(REQUEST_TIMEOUT).method(sent.method(), body);
    sent.headers().forEach(builder::header);
    return builder.build();
  }

  private static HttpClient client(HttpClient.Redirect redirect) {
    return HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1)
        .connectTimeout(CONNECT_TIMEOUT)
        .followRedirects(redirect)
        .build();
  }
}
