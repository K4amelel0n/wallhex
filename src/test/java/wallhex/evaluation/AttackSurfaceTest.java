package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.capture.CapturedResponse;
import wallhex.surface.StaticResource;

public class AttackSurfaceTest {

  @TempDir Path dir;

  @Nested
  class FromRequests {

    @Test
    void shouldKeepStaticAndDynamicEndpointsApart() {
      AttackSurface surface =
          AttackSurface.fromRequests(
              List.of(
                  answered("http://app.test/rest/search?q=a", "fetch"),
                  answered("http://app.test/main.js", "script")));

      assertEquals(Set.of(new Endpoint("GET", "/rest/search")), surface.endpoints());
      assertEquals(Set.of(new Endpoint("GET", "/main.js")), surface.staticEndpoints());
    }

    @Test
    void shouldKeepEarliestTimeOfEndpoint() {
      Instant early = Instant.parse("2026-12-10T12:00:00Z");
      AttackSurface surface =
          AttackSurface.fromRequests(
              List.of(
                  answeredAt("http://app.test/rest/search?q=b", early.plusSeconds(20)),
                  answeredAt("http://app.test/rest/search?q=a", early),
                  answeredAt("http://app.test/rest/search?q=c", early.plusSeconds(40))));

      assertEquals(Map.of(new Endpoint("GET", "/rest/search"), early), surface.firstSeen());
    }

    @Test
    void shouldLeaveEndpointWithoutTimeOutOfFirstSeen() {
      AttackSurface surface =
          AttackSurface.fromRequests(List.of(answered("http://app.test/rest/search", "fetch")));

      assertEquals(Map.of(), surface.firstSeen());
      assertEquals(Set.of(new Endpoint("GET", "/rest/search")), surface.endpoints());
    }

    @Test
    void shouldNotTrackTimeOfStaticEndpoint() {
      AttackSurface surface =
          AttackSurface.fromRequests(
              List.of(
                  answeredAt("http://app.test/main.js", Instant.parse("2026-12-10T12:00:00Z"))));

      assertEquals(Map.of(), surface.firstSeen());
    }

    @Test
    void shouldNotCreateVectorsFromStaticRequest() {
      AttackSurface surface =
          AttackSurface.fromRequests(List.of(answered("http://app.test/main.js?v=123", "script")));

      assertEquals(Set.of(), surface.vectors());
    }

    @Test
    void shouldClassifyByPathNotByQuery() {
      AttackSurface surface =
          AttackSurface.fromRequests(
              List.of(answered("http://app.test/rest/file?name=a.js", "xhr")));

      assertEquals(Set.of(new Endpoint("GET", "/rest/file")), surface.endpoints());
      assertEquals(Set.of(), surface.staticEndpoints());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "http://app.test/main.js",
          "http://app.test/main.js/",
          "http://app.test/main.js#top",
          "http://app.test/page#main.js",
          "http://app.test/assets.js/123",
          "http://app.test",
          "/styles.css"
        })
    void shouldClassifyByNormalizedEndpointPath(String url) {
      Endpoint endpoint = VectorExtractor.extract("GET", url, null).endpoint();

      AttackSurface surface = AttackSurface.fromRequests(List.of(answered(url, "fetch")));

      assertEquals(
          StaticResource.isStatic(endpoint.path()), surface.staticEndpoints().contains(endpoint));
    }

    @Test
    void shouldExcludeEndpointWithoutResponse() {
      AttackSurface surface =
          AttackSurface.fromRequests(
              List.of(
                  answered("http://app.test/rest/search", "fetch"),
                  new CapturedRequest("http://app.test/rest", "GET", null, "fetch")));

      assertEquals(Set.of(new Endpoint("GET", "/rest/search")), surface.endpoints());
      assertEquals(Set.of(new Endpoint("GET", "/rest")), surface.excludedEndpoints());
    }

    @Test
    void shouldNotExcludeEndpointThatAlsoHasAResponse() {
      AttackSurface surface =
          AttackSurface.fromRequests(
              List.of(
                  answered("http://app.test/api/Feedbacks/", "fetch"),
                  new CapturedRequest("http://app.test/api/Feedbacks", "GET", null, "fetch"),
                  answered("http://app.test/main.js", "script"),
                  new CapturedRequest("http://app.test/main.js", "GET", null, "script")));

      assertEquals(Set.of(), surface.excludedEndpoints());
    }

    private CapturedRequest answeredAt(String url, Instant startedAt) {
      return new CapturedRequest(
          url,
          "GET",
          null,
          "fetch",
          Map.of(),
          new CapturedResponse(200, Map.of(), 1, 1),
          startedAt);
    }

    private CapturedRequest answered(String url, String resourceType) {
      return new CapturedRequest(
          url, "GET", null, resourceType, Map.of(), new CapturedResponse(200, Map.of(), 0, 1));
    }
  }

  @Nested
  class FromHar {

    @Test
    void shouldExcludeEntriesWithoutResponseAndKeepThem() throws IOException {
      Path har = dir.resolve("test.har");
      Files.writeString(
          har,
          """
          {"log":{"entries":[
            {"request":{"method":"GET","url":"http://app.test/rest/search"},
             "response":{"status":200,"headers":[]}},
            {"request":{"method":"GET","url":"http://app.test/rest"},
             "response":{"status":0,"headers":[]}}
          ]}}
          """);

      AttackSurface surface = AttackSurface.fromHar(har);

      assertEquals(Set.of(new Endpoint("GET", "/rest/search")), surface.endpoints());
      assertEquals(Set.of(new Endpoint("GET", "/rest")), surface.excludedEndpoints());
    }

    @Test
    void shouldNotExcludeEndpointThatAlsoHasAResponse() throws IOException {
      Path har = dir.resolve("answered.har");
      Files.writeString(
          har,
          """
          {"log":{"entries":[
            {"request":{"method":"GET","url":"http://app.test/api/Feedbacks/"},
             "response":{"status":200,"headers":[]}},
            {"request":{"method":"GET","url":"http://app.test/api/Feedbacks"},
             "response":{"status":0,"headers":[]}}
          ]}}
          """);

      AttackSurface surface = AttackSurface.fromHar(har);

      assertEquals(Set.of(), surface.excludedEndpoints());
    }
  }
}
