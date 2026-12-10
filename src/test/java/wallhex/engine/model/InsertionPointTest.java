package wallhex.engine.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.capture.CapturedRequest;

public class InsertionPointTest {

  private static final CapturedRequest REQUEST =
      new CapturedRequest("http://app.test/p/7?id=3", "get", null, "fetch");

  @Nested
  class Key {

    @Test
    void shouldCombineEndpointLocationAndName() {
      InsertionPoint point = new InsertionPoint(REQUEST, Location.QUERY, "id", "3");

      assertThat(point.key())
          .isEqualTo(
              new InsertionPointKey(new EndpointKey("GET", "/p/{id}"), Location.QUERY, "id"));
    }

    @Test
    void shouldKeepOriginalRequestAndValue() {
      InsertionPoint point = new InsertionPoint(REQUEST, Location.PATH, "1", "7");

      assertThat(point.key().endpoint().path()).isEqualTo("/p/{id}");
      assertThat(point.request()).isSameAs(REQUEST);
      assertThat(point.request().url()).isEqualTo("http://app.test/p/7?id=3");
      assertThat(point.originalValue()).isEqualTo("7");
    }

    @Test
    void shouldDifferByLocation() {
      InsertionPoint query = new InsertionPoint(REQUEST, Location.QUERY, "id", "3");
      InsertionPoint cookie = new InsertionPoint(REQUEST, Location.COOKIE, "id", "3");

      assertThat(query.key()).isNotEqualTo(cookie.key());
    }
  }

  @Nested
  class Create {

    @Test
    void shouldRejectNullRequest() {
      assertThatThrownBy(() -> new InsertionPoint(null, Location.QUERY, "id", "3"))
          .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectNullLocation() {
      assertThatThrownBy(() -> new InsertionPoint(REQUEST, null, "id", "3"))
          .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectNullName() {
      assertThatThrownBy(() -> new InsertionPoint(REQUEST, Location.QUERY, null, "3"))
          .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectNullOriginalValue() {
      assertThatThrownBy(() -> new InsertionPoint(REQUEST, Location.QUERY, "id", null))
          .isInstanceOf(NullPointerException.class);
    }
  }
}
