package wallhex.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.model.CapturedRequest;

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
    }

    @Test
    void shouldKeepOrderAndDuplicates() {
      CapturedRequest search = get("http://app.test/rest/search");
      CapturedRequest script = get("http://app.test/main.js");
      CapturedRequest users = get("http://app.test/api/Users");

      FilteredRequests filtered =
          FilteredRequests.from(List.of(search, script, users, search, script));

      assertEquals(List.of(search, users, search), filtered.testable());
      assertEquals(List.of(script, script), filtered.staticRequests());
    }

    @Test
    void shouldReturnEmptyListsForNoRequests() {
      FilteredRequests filtered = FilteredRequests.from(List.of());

      assertEquals(List.of(), filtered.testable());
      assertEquals(List.of(), filtered.staticRequests());
    }

    private CapturedRequest get(String url) {
      return new CapturedRequest(url, "GET", null, "fetch");
    }
  }
}
