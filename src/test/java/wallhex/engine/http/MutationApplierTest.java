package wallhex.engine.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Location;

public class MutationApplierTest {

  private static final CapturedRequest REQUEST =
      new CapturedRequest(
          "http://app.test/api/users/7/?id=3&tag=a&tag=b#top",
          "POST",
          "{\"items\":[{\"id\":1,\"tags\":[\"x\"]}],\"active\":true}",
          "fetch",
          Map.of("content-type", "application/json", "cookie", "a=1;b=2"));

  private static CapturedRequest apply(Location location, String name, String value) {
    InsertionPoint point = new InsertionPoint(REQUEST, location, name, "original");
    return MutationApplier.apply(REQUEST, Mutation.setParam(point, value));
  }

  @Nested
  class Apply {

    @Test
    void shouldDropFragmentAndKeepTrailingSlash() {
      CapturedRequest applied = apply(Location.PATH, "1", "bob");

      assertThat(applied.url()).isEqualTo("http://app.test/api/bob/7/?id=3&tag=a&tag=b");
    }

    @Test
    void shouldReplaceEveryQueryPairWithSameName() {
      CapturedRequest applied = apply(Location.QUERY, "tag", "c d");

      assertThat(applied.url()).isEqualTo("http://app.test/api/users/7/?id=3&tag=c+d&tag=c+d");
    }

    @Test
    void shouldReplaceNestedJsonArrayLeaf() {
      CapturedRequest applied = apply(Location.JSON, "items[0].tags[0]", "y");

      assertThat(applied.body())
          .isEqualTo("{\"items\":[{\"id\":1,\"tags\":[\"y\"]}],\"active\":true}");
    }

    @Test
    void shouldWriteJsonValueAsString() {
      CapturedRequest applied = apply(Location.JSON, "active", "false");

      assertThat(applied.body()).contains("\"active\":\"false\"");
    }

    @Test
    void shouldNormalizeCookieSeparators() {
      CapturedRequest applied = apply(Location.COOKIE, "b", "3");

      assertThat(applied.headers()).containsEntry("cookie", "a=1; b=3");
    }

    @Test
    void shouldLetAddedHeaderOverrideCapturedHeader() {
      CapturedRequest applied =
          MutationApplier.apply(REQUEST, Mutation.addHeader("Content-Type", "text/plain"));

      assertThat(applied.headers()).containsEntry("content-type", "text/plain");
    }

    @Test
    void shouldDropCapturedResponse() {
      CapturedRequest captured =
          new CapturedRequest("http://app.test/", "GET", null, "fetch", Map.of(), null);

      assertThat(MutationApplier.apply(captured, Mutation.none()).response()).isNull();
    }

    static Stream<Arguments> missingPoints() {
      return Stream.of(
          Arguments.of(Location.PATH, "9"),
          Arguments.of(Location.QUERY, "missing"),
          Arguments.of(Location.FORM, "missing"),
          Arguments.of(Location.JSON, "items[5].id"),
          Arguments.of(Location.HEADER, "x-missing"),
          Arguments.of(Location.COOKIE, "missing"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("missingPoints")
    void shouldRejectPointThatIsNotInRequest(Location location, String name) {
      assertThatThrownBy(() -> apply(location, name, "x"))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining(name);
    }
  }
}
