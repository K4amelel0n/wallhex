package wallhex.engine.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import wallhex.crawler.capture.CapturedRequest;

public class RequestExclusionsTest {

  private static final RequestExclusions EXCLUSIONS =
      new RequestExclusions(List.of("logout", "Reset-Password"), Set.of("delete"));

  @Nested
  class Excludes {

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
      "GET, http://app.test/logout",
      "GET, http://app.test/api/LogOut?next=/",
      "POST, http://app.test/user/reset-password",
      "DELETE, http://app.test/api/items/1",
      "delete, http://app.test/api/items/1"
    })
    void shouldExcludeMatchingRequest(String method, String url) {
      assertThat(EXCLUSIONS.excludes(new CapturedRequest(url, method, null, "fetch"))).isTrue();
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
      "GET, http://app.test/api/items/1",
      "POST, http://app.test/login",
      "GET, http://app.test/search?q=logout",
      "GET, http://logout.test/home"
    })
    void shouldKeepOtherRequest(String method, String url) {
      assertThat(EXCLUSIONS.excludes(new CapturedRequest(url, method, null, "fetch"))).isFalse();
    }

    @Test
    void shouldKeepEveryRequestWhenEmpty() {
      RequestExclusions none = new RequestExclusions(List.of(), Set.of());

      assertThat(
              none.excludes(new CapturedRequest("http://app.test/logout", "DELETE", null, "fetch")))
          .isFalse();
    }
  }
}
