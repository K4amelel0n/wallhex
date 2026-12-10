package wallhex.engine.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.capture.CapturedRequest;

public class RepresentativesTest {

  private static final RequestExclusions NO_EXCLUSIONS = new RequestExclusions(List.of(), Set.of());

  @Nested
  class From {

    @Test
    void shouldKeepOnePointPerKeyWithFirstSeenRequest() {
      CapturedRequest first = request("GET", "http://app.test/p/1?id=1");
      CapturedRequest second = request("GET", "http://app.test/p/2?id=5&sort=a");

      Representatives representatives = Representatives.from(List.of(first, second), NO_EXCLUSIONS);

      assertThat(representatives.insertionPoints())
          .extracting(
              InsertionPoint::location,
              InsertionPoint::name,
              InsertionPoint::originalValue,
              InsertionPoint::request)
          .containsExactly(
              tuple(Location.PATH, "0", "p", first),
              tuple(Location.PATH, "1", "1", first),
              tuple(Location.QUERY, "id", "1", first),
              tuple(Location.QUERY, "sort", "a", second));
    }

    @Test
    void shouldKeepOriginalUrlWhileKeyUsesId() {
      CapturedRequest first = request("GET", "http://app.test/p/1?id=1");

      Representatives representatives = Representatives.from(List.of(first), NO_EXCLUSIONS);

      InsertionPoint segment = representatives.insertionPoints().get(1);
      assertThat(segment.originalValue()).isEqualTo("1");
      assertThat(segment.request().url()).isEqualTo("http://app.test/p/1?id=1");
      assertThat(segment.key().endpoint().path()).isEqualTo("/p/{id}");
    }

    @Test
    void shouldKeepOneSamplePerEndpointWithFirstSeenRequest() {
      CapturedRequest first = request("GET", "http://app.test/p/1?id=1");
      CapturedRequest second = request("GET", "http://app.test/p/2?id=5&sort=a");
      CapturedRequest post = request("POST", "http://app.test/p/3");
      CapturedRequest other = request("GET", "http://app.test/q");

      Representatives representatives =
          Representatives.from(List.of(first, second, post, other), NO_EXCLUSIONS);

      assertThat(representatives.samples())
          .extracting(Sample::request)
          .containsExactly(first, post, other);
    }

    @Test
    void shouldSkipExcludedRequestsBeforeDeduplication() {
      CapturedRequest logout = request("GET", "http://app.test/logout?id=1");
      CapturedRequest delete = request("DELETE", "http://app.test/p/1");
      CapturedRequest kept = request("GET", "http://app.test/p/1");
      RequestExclusions exclusions = new RequestExclusions(List.of("logout"), Set.of("DELETE"));

      Representatives representatives =
          Representatives.from(List.of(logout, delete, kept), exclusions);

      assertThat(representatives.samples()).extracting(Sample::request).containsExactly(kept);
      assertThat(representatives.insertionPoints())
          .extracting(InsertionPoint::request)
          .containsOnly(kept);
    }

    @Test
    void shouldGiveEmptyResultForNoRequests() {
      Representatives representatives = Representatives.from(List.of(), NO_EXCLUSIONS);

      assertThat(representatives.samples()).isEmpty();
      assertThat(representatives.insertionPoints()).isEmpty();
    }
  }

  private static CapturedRequest request(String method, String url) {
    return new CapturedRequest(url, method, null, "fetch");
  }
}
