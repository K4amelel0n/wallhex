package wallhex.crawler.browser;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.Timing;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.capture.CapturedResponse;

class NetworkMonitor {

  private static final Logger log = LoggerFactory.getLogger(NetworkMonitor.class);

  private final List<String> ignoredResourceTypes = List.of("websocket", "eventsource");
  private final Set<Request> requests = new HashSet<>();
  private final List<SeenRequest> requestsBuffer = new ArrayList<>();
  private long lastActivityNanos = System.nanoTime();

  private final long stepMs;
  private final long quietMs;
  private final long capMs;
  private final Set<String> waitHosts;
  private final Clock clock;

  public NetworkMonitor(Duration cap, Set<String> waitHosts) {
    this(50, 500, cap.toMillis(), waitHosts);
  }

  public NetworkMonitor(long stepMs, long quietMs, long capMs) {
    this(stepMs, quietMs, capMs, Set.of());
  }

  public NetworkMonitor(long stepMs, long quietMs, long capMs, Set<String> waitHosts) {
    this(stepMs, quietMs, capMs, waitHosts, Clock.systemUTC());
  }

  public NetworkMonitor(long stepMs, long quietMs, long capMs, Set<String> waitHosts, Clock clock) {
    this.clock = clock;
    this.waitHosts = waitHosts;
    this.stepMs = stepMs;
    this.quietMs = quietMs;
    this.capMs = capMs;
  }

  public List<CapturedRequest> captureRequests(Page page, Runnable action) {

    requestsBuffer.clear();
    action.run();

    lastActivityNanos = System.nanoTime();
    long deadlineNanos = lastActivityNanos + TimeUnit.MILLISECONDS.toNanos(capMs);

    boolean quiet = false;
    while (System.nanoTime() < deadlineNanos) {
      page.waitForTimeout(stepMs);

      long quietForMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - lastActivityNanos);
      if (requests.isEmpty() && quietForMs >= quietMs) {
        quiet = true;
        break;
      }
    }

    if (!quiet) {
      logInFlightAtCap();
    }

    return List.copyOf(requestsBuffer).stream().map(NetworkMonitor::toCapturedRequest).toList();
  }

  public void forgetInFlight() {
    if (!requests.isEmpty()) {
      log.info("Dropping {} in-flight request(s) of the unloaded document", requests.size());
      requests.clear();
    }
  }

  private void logInFlightAtCap() {
    if (!log.isInfoEnabled()) {
      return;
    }
    if (requests.isEmpty()) {
      log.info(
          "Network wait reached the {} ms cap with no request in flight (activity too recent)",
          capMs);
      return;
    }
    for (Request request : requests) {
      log.info(
          "Network wait reached the {} ms cap, still in flight: {} {} ({})",
          capMs,
          request.method(),
          request.url(),
          request.resourceType());
    }
  }

  public void onRequest(Request request) {
    if (ignoredResourceTypes.contains(request.resourceType())) {
      return;
    }
    requestsBuffer.add(new SeenRequest(request, clock.instant()));
    if (countsForWait(request)) {
      requests.add(request);
      lastActivityNanos = System.nanoTime();
    }
  }

  private boolean countsForWait(Request request) {
    if (waitHosts.isEmpty()) {
      return true;
    }
    try {
      String host = URI.create(request.url()).getHost();
      return host != null && waitHosts.contains(host.toLowerCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return true;
    }
  }

  public void onRequestFinished(Request request) {
    requestEnded(request);
  }

  public void onRequestFailed(Request request) {
    requestEnded(request);
  }

  private void requestEnded(Request request) {
    if (requests.remove(request)) {
      lastActivityNanos = System.nanoTime();
    }
  }

  private static CapturedRequest toCapturedRequest(SeenRequest seen) {
    Request request = seen.request();
    return new CapturedRequest(
        request.url(),
        request.method(),
        request.postData(),
        request.resourceType(),
        headersOf(request),
        responseOf(request),
        seen.startedAt());
  }

  private record SeenRequest(Request request, Instant startedAt) {}

  private static CapturedResponse responseOf(Request request) {
    Response response = request.existingResponse();
    if (response == null) {
      return null;
    }
    return new CapturedResponse(
        response.status(), responseHeadersOf(response), lengthOf(response), durationOf(request));
  }

  private static Map<String, String> responseHeadersOf(Response response) {
    try {
      return response.allHeaders();
    } catch (PlaywrightException e) {
      return response.headers();
    }
  }

  private static long lengthOf(Response response) {
    try {
      return response.body().length;
    } catch (PlaywrightException e) {
      return CapturedResponse.UNKNOWN;
    }
  }

  private static double durationOf(Request request) {
    Timing timing = request.timing();
    return timing == null || timing.responseEnd < 0 ? -1 : timing.responseEnd;
  }

  private static Map<String, String> headersOf(Request request) {
    try {
      return request.allHeaders();
    } catch (PlaywrightException e) {
      return request.headers();
    }
  }
}
