package wallhex.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.capture.CapturedResponse;

public class FilteredRequestsTest {

  @Nested
  class From {

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "http://app.test/main.js",
          "http://app.test/main.js?v=123",
          "http://app.test/main.js#top",
          "http://app.test/main.js/",
          "http://app.test/assets/i18n/en.JS",
          "/styles.css"
        })
    void shouldMarkRequestAsStatic(String url) {
      CapturedRequest request = get(url);

      FilteredRequests filtered = FilteredRequests.from(List.of(request));

      assertEquals(List.of(request), filtered.staticRequests());
      assertEquals(List.of(), filtered.testable());
      assertEquals(List.of(), filtered.unanswered());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "http://app.test/rest/products/search?q=a",
          "http://app.test/rest/file?name=a.js",
          "http://app.test/page#main.js",
          "http://app.test",
          "http://app.test/",
          "http://app.test/rest/v1.2/login",
          "http://app.test/assets.js/data"
        })
    void shouldMarkRequestAsTestable(String url) {
      CapturedRequest request = get(url);

      FilteredRequests filtered = FilteredRequests.from(List.of(request));

      assertEquals(List.of(request), filtered.testable());
      assertEquals(List.of(), filtered.staticRequests());
      assertEquals(List.of(), filtered.unanswered());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "http://app.test/rest/products/search?q=a",
          "http://app.test/main.js",
          "/styles.css"
        })
    void shouldMarkRequestWithoutResponseAsUnanswered(String url) {
      CapturedRequest request = new CapturedRequest(url, "GET", null, "fetch");

      FilteredRequests filtered = FilteredRequests.from(List.of(request));

      assertEquals(List.of(request), filtered.unanswered());
      assertEquals(List.of(), filtered.testable());
      assertEquals(List.of(), filtered.staticRequests());
    }

    @Test
    void shouldKeepOrderAndDuplicates() {
      CapturedRequest search = get("http://app.test/rest/search");
      CapturedRequest script = get("http://app.test/main.js");
      CapturedRequest users = get("http://app.test/api/Users");
      CapturedRequest failed = new CapturedRequest("http://app.test/rest", "GET", null, "fetch");

      FilteredRequests filtered =
          FilteredRequests.from(List.of(search, script, failed, users, search, script, failed));

      assertEquals(List.of(search, users, search), filtered.testable());
      assertEquals(List.of(script, script), filtered.staticRequests());
      assertEquals(List.of(failed, failed), filtered.unanswered());
    }

    @Test
    void shouldReturnEmptyListsForNoRequests() {
      FilteredRequests filtered = FilteredRequests.from(List.of());

      assertEquals(List.of(), filtered.testable());
      assertEquals(List.of(), filtered.staticRequests());
      assertEquals(List.of(), filtered.unanswered());
    }

    private CapturedRequest get(String url) {
      return new CapturedRequest(
          url, "GET", null, "fetch", Map.of(), new CapturedResponse(200, Map.of(), 0, 1));
    }
  }
}
