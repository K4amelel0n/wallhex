package wallhex.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class PathNormalizerTest {

  @Nested
  class Normalize {

    @ParameterizedTest(name = "{0}")
    @CsvSource({
      "/api/Products/1, /api/Products/{id}",
      "/api/Products/42/reviews, /api/Products/{id}/reviews",
      "/a/1/b/2, /a/{id}/b/{id}"
    })
    void shouldReplaceDigitSegmentWithId(String path, String expected) {
      assertEquals(expected, PathNormalizer.normalize(path));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
      "/rest/v1/user, /rest/v1/user",
      "/item-12, /item-12",
      "/api/1.5, /api/1.5",
      "/u/3f2504e0-4f89-11d3-9a0c-0305e82c3301, /u/3f2504e0-4f89-11d3-9a0c-0305e82c3301"
    })
    void shouldKeepSegmentThatIsNotOnlyDigits(String path, String expected) {
      assertEquals(expected, PathNormalizer.normalize(path));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"/api/Users/, /api/Users", "/api//Users, /api/Users", "/, /"})
    void shouldDropEmptySegments(String path, String expected) {
      assertEquals(expected, PathNormalizer.normalize(path));
    }

    @Test
    void shouldMapEmptyPathToRoot() {
      assertEquals("/", PathNormalizer.normalize(""));
    }
  }
}
