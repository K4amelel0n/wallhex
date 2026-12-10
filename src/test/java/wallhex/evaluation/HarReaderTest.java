package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.capture.CapturedResponse;

public class HarReaderTest {

  @TempDir Path dir;

  @Nested
  class Read {

    @Test
    void shouldReadStatusHeadersLengthAndDuration() throws IOException {
      Path har =
          har(
              """
              {"request":{"method":"GET","url":"http://app.test/a"},
               "response":{"status":200,
                 "headers":[{"name":"Content-Type","value":"application/json"}],
                 "content":{"size":42},"bodySize":10},
               "time":12.5}
              """);

      CapturedResponse response = onlyRequest(har).response();

      assertEquals(
          new CapturedResponse(200, Map.of("content-type", "application/json"), 42, 12.5),
          response);
    }

    @Test
    void shouldFallBackToBodySizeWhenContentSizeIsMissing() throws IOException {
      Path har =
          har(
              """
              {"request":{"method":"GET","url":"http://app.test/a"},
               "response":{"status":200,"headers":[],"bodySize":7},"time":1}
              """);

      assertEquals(7, onlyRequest(har).response().length());
    }

    @Test
    void shouldReadStartTimeOfEntry() throws IOException {
      Path har =
          har(
              """
              {"startedDateTime":"2026-12-06T15:58:24.250Z",
               "request":{"method":"GET","url":"http://app.test/a"},
               "response":{"status":200,"headers":[],"bodySize":1},"time":1}
              """);

      assertEquals(Instant.parse("2026-12-06T15:58:24.250Z"), onlyRequest(har).startedAt());
    }

    @Test
    void shouldReadStartTimeWithOffset() throws IOException {
      Path har =
          har(
              """
              {"startedDateTime":"2026-12-06T16:58:24+01:00",
               "request":{"method":"GET","url":"http://app.test/a"},
               "response":{"status":200,"headers":[],"bodySize":1},"time":1}
              """);

      assertEquals(Instant.parse("2026-12-06T15:58:24Z"), onlyRequest(har).startedAt());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("entriesWithoutValidStartTime")
    void shouldLeaveStartTimeEmpty(String reason, String startField) throws IOException {
      Path har =
          har(
              "{"
                  + startField
                  + "\"request\":{\"method\":\"GET\",\"url\":\"http://app.test/a\"},"
                  + "\"response\":{\"status\":200,\"headers\":[],\"bodySize\":1},\"time\":1}");

      assertNull(onlyRequest(har).startedAt());
    }

    static Stream<Arguments> entriesWithoutValidStartTime() {
      return Stream.of(
          Arguments.of("missing", ""),
          Arguments.of("malformed", "\"startedDateTime\":\"yesterday\","));
    }

    @Test
    void shouldMarkLengthAndDurationUnknownWhenAbsent() throws IOException {
      Path har =
          har(
              """
              {"request":{"method":"GET","url":"http://app.test/a"},
               "response":{"status":204,"headers":[]}}
              """);

      CapturedResponse response = onlyRequest(har).response();

      assertEquals(CapturedResponse.UNKNOWN, response.length());
      assertEquals(-1, response.durationMs());
    }

    @Test
    void shouldLeaveResponseEmptyWhenStatusIsZero() throws IOException {
      Path har =
          har(
              """
              {"request":{"method":"GET","url":"http://app.test/a"},
               "response":{"status":0,"headers":[]}}
              """);

      assertNull(onlyRequest(har).response());
    }
  }

  private Path har(String entry) throws IOException {
    Path file = dir.resolve("test.har");
    Files.writeString(file, "{\"log\":{\"entries\":[" + entry + "]}}");
    return file;
  }

  private static CapturedRequest onlyRequest(Path har) throws IOException {
    List<CapturedRequest> requests = HarReader.read(har);
    assertEquals(1, requests.size());
    return requests.getFirst();
  }
}
