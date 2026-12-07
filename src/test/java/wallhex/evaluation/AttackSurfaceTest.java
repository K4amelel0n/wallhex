package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.model.CapturedRequest;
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
                  new CapturedRequest("http://app.test/rest/search?q=a", "GET", null, "fetch"),
                  new CapturedRequest("http://app.test/main.js", "GET", null, "script")));

      assertEquals(Set.of(new Endpoint("GET", "/rest/search")), surface.endpoints());
      assertEquals(Set.of(new Endpoint("GET", "/main.js")), surface.staticEndpoints());
    }

    @Test
    void shouldNotCreateVectorsFromStaticRequest() {
      AttackSurface surface =
          AttackSurface.fromRequests(
              List.of(new CapturedRequest("http://app.test/main.js?v=123", "GET", null, "script")));

      assertEquals(Set.of(), surface.vectors());
    }

    @Test
    void shouldClassifyByPathNotByQuery() {
      AttackSurface surface =
          AttackSurface.fromRequests(
              List.of(
                  new CapturedRequest("http://app.test/rest/file?name=a.js", "GET", null, "xhr")));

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

      AttackSurface surface =
          AttackSurface.fromRequests(List.of(new CapturedRequest(url, "GET", null, "fetch")));

      assertEquals(
          StaticResource.isStatic(endpoint.path()), surface.staticEndpoints().contains(endpoint));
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
