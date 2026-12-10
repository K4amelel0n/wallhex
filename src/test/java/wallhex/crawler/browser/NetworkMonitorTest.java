package wallhex.crawler.browser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.Timing;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.capture.CapturedResponse;

public class NetworkMonitorTest {

  private static final long STEP_MS = 10;
  private static final long QUIET_MS = 50;
  private static final long CAP_MS = 500;
  private static final Instant STARTED = Instant.parse("2026-12-10T12:00:00Z");

  private NetworkMonitor monitor;
  private Page page;

  @BeforeEach
  void setUp() {
    monitor =
        new NetworkMonitor(
            STEP_MS, QUIET_MS, CAP_MS, Set.of(), Clock.fixed(STARTED, ZoneOffset.UTC));
    page = sleepingPage();
  }

  @Nested
  class OnRequest {

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"fetch", "xhr", "document", "image", "script", "stylesheet", "font"})
    void shouldBufferEveryResourceType(String type) {
      Request request = request(type);

      List<CapturedRequest> captured = monitor.captureRequests(page, () -> startAndFinish(request));

      assertEquals(List.of(capturedAt("http://app.test/" + type, type, STARTED)), captured);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"image", "script", "fetch"})
    void shouldWaitUntilCapWhenRequestNeverFinishes(String type) {
      Request request = request(type);

      long elapsedMs =
          elapsedMs(() -> monitor.captureRequests(page, () -> monitor.onRequest(request)));

      assertTrue(elapsedMs >= CAP_MS, "elapsed " + elapsedMs + " ms, expected at least the cap");
    }

    @Test
    void shouldNotWaitForRequestToHostOutsideWaitHosts() {
      NetworkMonitor scoped = new NetworkMonitor(STEP_MS, QUIET_MS, CAP_MS, Set.of("app.test"));
      Request external = request("fetch");
      when(external.url()).thenReturn("https://fonts.gstatic.com/icon.svg");

      long elapsedMs =
          elapsedMs(() -> scoped.captureRequests(page, () -> scoped.onRequest(external)));

      assertTrue(elapsedMs < CAP_MS, "elapsed " + elapsedMs + " ms, expected less than the cap");
    }

    @Test
    void shouldWaitForRequestToHostInsideWaitHosts() {
      NetworkMonitor scoped = new NetworkMonitor(STEP_MS, QUIET_MS, CAP_MS, Set.of("app.test"));
      Request internal = request("fetch");

      long elapsedMs =
          elapsedMs(() -> scoped.captureRequests(page, () -> scoped.onRequest(internal)));

      assertTrue(elapsedMs >= CAP_MS, "elapsed " + elapsedMs + " ms, expected at least the cap");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"websocket", "eventsource"})
    void shouldIgnoreLongLivedConnection(String type) {
      Request request = request(type);

      List<CapturedRequest> captured = new ArrayList<>();
      long elapsedMs =
          elapsedMs(
              () ->
                  captured.addAll(monitor.captureRequests(page, () -> monitor.onRequest(request))));

      assertEquals(List.of(), captured);
      assertTrue(elapsedMs < CAP_MS, "elapsed " + elapsedMs + " ms, expected less than the cap");
    }
  }

  @Nested
  class ResponseData {

    @Test
    void shouldCaptureStatusHeadersLengthAndDuration() {
      Request request = request("fetch");
      Response response = response(200, Map.of("content-type", "application/json"), "abcd");
      when(request.existingResponse()).thenReturn(response);
      when(request.timing()).thenReturn(timingEndingAt(42.5));

      List<CapturedRequest> captured = monitor.captureRequests(page, () -> startAndFinish(request));

      assertEquals(
          new CapturedResponse(200, Map.of("content-type", "application/json"), 4, 42.5),
          captured.getFirst().response());
    }

    @Test
    void shouldLeaveResponseEmptyWhenNoneArrived() {
      Request request = request("fetch");

      List<CapturedRequest> captured = monitor.captureRequests(page, () -> startAndFinish(request));

      assertNull(captured.getFirst().response());
    }

    @Test
    void shouldMarkLengthUnknownWhenBodyIsUnavailable() {
      Request request = request("fetch");
      Response response = response(302, Map.of(), "");
      when(response.body()).thenThrow(new PlaywrightException("redirect"));
      when(request.existingResponse()).thenReturn(response);
      when(request.timing()).thenReturn(timingEndingAt(10));

      List<CapturedRequest> captured = monitor.captureRequests(page, () -> startAndFinish(request));

      assertEquals(CapturedResponse.UNKNOWN, captured.getFirst().response().length());
    }

    @Test
    void shouldMarkDurationUnknownWhenTimingIsNotAvailable() {
      Request request = request("fetch");
      Response response = response(200, Map.of(), "a");
      when(request.existingResponse()).thenReturn(response);
      when(request.timing()).thenReturn(timingEndingAt(-1));

      List<CapturedRequest> captured = monitor.captureRequests(page, () -> startAndFinish(request));

      assertEquals(-1, captured.getFirst().response().durationMs());
    }
  }

  @Nested
  class OnRequestFinished {

    @Test
    void shouldStopWaitingWhenRequestFinishesDuringWait() {

      Request request = request("fetch");
      Page finishingPage = pageRunningOnCall(3, () -> monitor.onRequestFinished(request));

      long elapsedMs =
          elapsedMs(() -> monitor.captureRequests(finishingPage, () -> monitor.onRequest(request)));

      assertTrue(elapsedMs >= QUIET_MS, "elapsed " + elapsedMs + " ms, expected the quiet period");
      assertTrue(elapsedMs < CAP_MS, "elapsed " + elapsedMs + " ms, expected less than the cap");
    }

    @Test
    void shouldKeepWaitingWhenUnknownRequestFinishesDuringWait() {

      Request trackedRequest = request("fetch");
      Request unknownRequest = request("fetch");

      Page finishingPage = pageRunningOnCall(3, () -> monitor.onRequestFinished(unknownRequest));

      long elapsedMs =
          elapsedMs(
              () ->
                  monitor.captureRequests(finishingPage, () -> monitor.onRequest(trackedRequest)));

      assertTrue(elapsedMs >= CAP_MS, "elapsed " + elapsedMs + " ms, expected the cap period");
    }
  }

  @Nested
  class OnRequestFailed {

    @Test
    void shouldStopWaitingWhenRequestFailedDuringWait() {

      Request request = request("fetch");
      Page failingPage = pageRunningOnCall(3, () -> monitor.onRequestFailed(request));

      long elapsedMs =
          elapsedMs(() -> monitor.captureRequests(failingPage, () -> monitor.onRequest(request)));

      assertTrue(elapsedMs >= QUIET_MS, "elapsed " + elapsedMs + " ms, expected the quiet period");
      assertTrue(elapsedMs < CAP_MS, "elapsed " + elapsedMs + " ms, expected less than the cap");
    }
  }

  @Nested
  class CaptureRequests {

    @Test
    void shouldClearBufferBetweenActions() {

      Request requestA = request("fetch");
      Request requestB = request("document");
      Page finishingPage = pageRunningOnCall(3, () -> monitor.onRequestFinished(requestB));

      monitor.captureRequests(page, () -> startAndFinish(requestA));

      List<CapturedRequest> captured =
          monitor.captureRequests(finishingPage, () -> monitor.onRequest(requestB));

      assertEquals(List.of(capturedAt("http://app.test/document", "document", STARTED)), captured);
    }

    @Test
    void shouldKeepEarlierResultUnchangedByLaterAction() {

      Request requestA = request("fetch");
      Request requestB = request("document");

      List<CapturedRequest> firstResult =
          monitor.captureRequests(page, () -> startAndFinish(requestA));
      monitor.captureRequests(page, () -> startAndFinish(requestB));

      assertEquals(List.of(capturedAt("http://app.test/fetch", "fetch", STARTED)), firstResult);
    }

    @Test
    void shouldRecordWhenEachRequestStarted() {

      Instant[] now = {STARTED};
      Clock ticking =
          new Clock() {
            @Override
            public ZoneId getZone() {
              return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
              return this;
            }

            @Override
            public Instant instant() {
              return now[0];
            }
          };
      NetworkMonitor timed = new NetworkMonitor(STEP_MS, QUIET_MS, CAP_MS, Set.of(), ticking);
      Request first = request("document");
      Request second = request("fetch");

      List<CapturedRequest> captured =
          timed.captureRequests(
              page,
              () -> {
                startAndFinish(first, timed);
                now[0] = STARTED.plus(Duration.ofSeconds(5));
                startAndFinish(second, timed);
              });

      assertEquals(
          List.of(STARTED, STARTED.plusSeconds(5)),
          captured.stream().map(CapturedRequest::startedAt).toList());
    }

    @Test
    void shouldKeepRequestsInStartOrder() {

      Request document = request("document");
      Request xhr = request("xhr");
      Request fetch = request("fetch");

      List<CapturedRequest> captured =
          monitor.captureRequests(
              page,
              () -> {
                startAndFinish(document);
                startAndFinish(xhr);
                startAndFinish(fetch);
              });

      assertEquals(
          List.of("document", "xhr", "fetch"),
          captured.stream().map(CapturedRequest::resourceType).toList());
    }

    @Test
    void shouldReturnEmptyResultAfterQuietPeriodWhenActionSendsNoRequests() {

      List<CapturedRequest> captured = new ArrayList<>();
      long elapsedMs = elapsedMs(() -> captured.addAll(monitor.captureRequests(page, () -> {})));

      assertEquals(List.of(), captured);
      assertTrue(elapsedMs >= QUIET_MS, "elapsed " + elapsedMs + " ms, expected the quiet period");
      assertTrue(elapsedMs < CAP_MS, "elapsed " + elapsedMs + " ms, expected less than the cap");
    }

    @Test
    void shouldCaptureLateRequestWhenPreviousActivityIsOld() throws InterruptedException {

      Request earlier = request("document");
      Request late = request("fetch");

      monitor.captureRequests(page, () -> startAndFinish(earlier));
      Thread.sleep(QUIET_MS * 2);

      Page latePage = pageRunningOnCall(2, () -> startAndFinish(late));
      List<CapturedRequest> captured = monitor.captureRequests(latePage, () -> {});

      assertEquals(List.of(capturedAt("http://app.test/fetch", "fetch", STARTED)), captured);
    }
  }

  @Nested
  class CapDiagnostics {

    @Test
    void shouldLogRequestStillInFlightAtCap() {
      Logger logger = (Logger) org.slf4j.LoggerFactory.getLogger(NetworkMonitor.class);
      ListAppender<ILoggingEvent> appender = new ListAppender<>();
      appender.start();
      logger.addAppender(appender);
      try {
        Request request = request("fetch");

        monitor.captureRequests(page, () -> monitor.onRequest(request));

        assertTrue(
            appender.list.stream()
                .anyMatch(e -> e.getFormattedMessage().contains("http://app.test/fetch")),
            "expected the in-flight request URL in the log");
      } finally {
        logger.detachAppender(appender);
      }
    }
  }

  private void startAndFinish(Request request) {
    startAndFinish(request, monitor);
  }

  private static void startAndFinish(Request request, NetworkMonitor target) {
    target.onRequest(request);
    target.onRequestFinished(request);
  }

  private static CapturedRequest capturedAt(String url, String type, Instant startedAt) {
    return new CapturedRequest(url, "GET", null, type, Map.of(), null, startedAt);
  }

  private static long elapsedMs(Runnable action) {
    long start = System.nanoTime();
    action.run();
    return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
  }

  private static Response response(int status, Map<String, String> headers, String body) {
    Response response = mock(Response.class);
    when(response.status()).thenReturn(status);
    when(response.allHeaders()).thenReturn(headers);
    when(response.body()).thenReturn(body.getBytes(StandardCharsets.UTF_8));
    return response;
  }

  private static Timing timingEndingAt(double responseEnd) {
    Timing timing = new Timing();
    timing.responseEnd = responseEnd;
    return timing;
  }

  private static Request request(String resourceType) {
    Request request = mock(Request.class);
    when(request.resourceType()).thenReturn(resourceType);
    when(request.url()).thenReturn("http://app.test/" + resourceType);
    when(request.method()).thenReturn("GET");
    return request;
  }

  private static Page sleepingPage() {
    Page page = mock(Page.class);
    doAnswer(
            invocation -> {
              double ms = invocation.getArgument(0);
              Thread.sleep((long) ms);
              return null;
            })
        .when(page)
        .waitForTimeout(anyDouble());
    return page;
  }

  private static Page pageRunningOnCall(int call, Runnable action) {
    Page page = mock(Page.class);
    AtomicInteger count = new AtomicInteger();

    doAnswer(
            invocation -> {
              if (count.incrementAndGet() == call) action.run();
              double ms = invocation.getArgument(0);
              Thread.sleep((long) ms);
              return null;
            })
        .when(page)
        .waitForTimeout(anyDouble());
    return page;
  }
}
