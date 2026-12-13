package wallhex.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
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
import wallhex.crawler.browser.ElementTarget;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.capture.CapturedResponse;
import wallhex.crawler.capture.PageRequest;
import wallhex.crawler.capture.TaskRequest;
import wallhex.crawler.graph.ClientGraph;
import wallhex.crawler.result.CrawlCounters;
import wallhex.crawler.result.CrawlResult;
import wallhex.crawler.task.ClickTask;

public class RequestsFileTest {

  private static final String HOME = "http://app.test/";

  private static final CapturedRequest LOGIN =
      new CapturedRequest(
          "http://app.test/rest/user/login",
          "POST",
          "{\"email\":\"a@b.c\"}",
          "xhr",
          Map.of("content-type", "application/json"),
          new CapturedResponse(401, Map.of("content-type", "text/plain"), 12, 3.5));

  private static final CapturedRequest SCRIPT =
      new CapturedRequest("http://app.test/main.js", "GET", null, "script");

  @TempDir Path dir;

  @Nested
  class RequestsOf {

    @Test
    void shouldPutTaskRequestsBeforePageRequests() {
      assertEquals(List.of(LOGIN, SCRIPT), RequestsFile.requestsOf(resultWith(LOGIN, SCRIPT)));
    }
  }

  @Nested
  class Write {

    @Test
    void shouldCreateMissingParentDirectories() throws IOException {
      Path file = dir.resolve("results/run/requests.json");

      RequestsFile.write(resultWith(LOGIN, SCRIPT), file);

      assertTrue(Files.exists(file));
    }

    @Test
    void shouldWriteGivenRequestsInOrder() throws IOException {
      Path file = dir.resolve("requests.json");

      RequestsFile.write(List.of(SCRIPT, LOGIN), file);

      assertEquals(List.of(SCRIPT, LOGIN), RequestsFile.read(file));
    }
  }

  @Nested
  class Read {

    @Test
    void shouldReturnRequestsEqualToWrittenOnes() throws IOException {
      Path file = dir.resolve("requests.json");

      RequestsFile.write(resultWith(LOGIN, SCRIPT), file);

      assertEquals(List.of(LOGIN, SCRIPT), RequestsFile.read(file));
    }

    @Test
    void shouldKeepStartTimeOfRequest() throws IOException {
      Path file = dir.resolve("requests.json");
      CapturedRequest timed =
          new CapturedRequest(
              "http://app.test/a",
              "GET",
              null,
              "fetch",
              Map.of(),
              null,
              Instant.parse("2026-12-10T12:00:01.500Z"));

      RequestsFile.write(resultWith(timed, SCRIPT), file);

      assertEquals(List.of(timed, SCRIPT), RequestsFile.read(file));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("oldFileShapes")
    void shouldReadFileWithoutResponse(String shape, String json) throws IOException {
      Path file = dir.resolve("old.json");
      Files.writeString(file, json);

      assertEquals(
          List.of(new CapturedRequest("http://app.test/a", "GET", null, "fetch")),
          RequestsFile.read(file));
    }

    static Stream<Arguments> oldFileShapes() {
      return Stream.of(
          Arguments.of(
              "no headers, no response",
              """
              [{"url":"http://app.test/a","method":"GET","body":null,"resourceType":"fetch"}]
              """),
          Arguments.of(
              "headers, no response",
              """
              [{"url":"http://app.test/a","method":"GET","body":null,"resourceType":"fetch",
                "headers":{}}]
              """),
          Arguments.of(
              "headers, null response",
              """
              [{"url":"http://app.test/a","method":"GET","body":null,"resourceType":"fetch",
                "headers":{},"response":null}]
              """));
    }
  }

  private static CrawlResult resultWith(CapturedRequest taskRequest, CapturedRequest pageRequest) {
    ClickTask task = new ClickTask(HOME, new ElementTarget("#login", "login", "Login"), 1);
    return new CrawlResult(
        new ClientGraph(HOME),
        List.of(new TaskRequest(task, taskRequest)),
        List.of(new PageRequest(HOME, pageRequest)),
        List.of(),
        List.of(),
        new CrawlCounters(0, 0, 0, 0, 0, Map.of(), Map.of()),
        List.of(),
        Duration.ZERO);
  }
}
