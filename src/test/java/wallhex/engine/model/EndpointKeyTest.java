package wallhex.engine.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import wallhex.crawler.capture.CapturedRequest;

public class EndpointKeyTest {

  @Nested
  class Of {

    @ParameterizedTest(name = "{0}")
    @CsvSource({
      "http://app.test/p/1, /p/{id}",
      "http://app.test/p/2?id=5&sort=a, /p/{id}",
      "http://app.test/rest/user#top, /rest/user",
      "http://app.test, /",
      "/api/Products/42/reviews, /api/Products/{id}/reviews"
    })
    void shouldUseNormalizedPathWithoutQueryAndFragment(String url, String expectedPath) {
      EndpointKey key = EndpointKey.of(new CapturedRequest(url, "GET", null, "fetch"));

      assertThat(key).isEqualTo(new EndpointKey("GET", expectedPath));
    }

    @Test
    void shouldUppercaseMethod() {
      EndpointKey key =
          EndpointKey.of(new CapturedRequest("http://app.test/a", "post", null, "fetch"));

      assertThat(key.method()).isEqualTo("POST");
    }

    @Test
    void shouldGiveSameKeyForRequestsDifferingOnlyInIdAndQuery() {
      EndpointKey first =
          EndpointKey.of(new CapturedRequest("http://app.test/p/1?id=1", "GET", null, "fetch"));
      EndpointKey second =
          EndpointKey.of(
              new CapturedRequest("http://app.test/p/2?id=5&sort=a", "GET", null, "fetch"));

      assertThat(first).isEqualTo(second);
    }
  }
}
