package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class StaticResourceTest {

  @Nested
  class IsStatic {

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "/main.js",
          "/styles.css",
          "/assets/public/images/logo.png",
          "/assets/public/images/products/mug-1x.avif",
          "/media/font.woff2",
          "/main.js.map",
          "/assets/i18n/en.JS"
        })
    void shouldAcceptStaticExtension(String path) {
      assertTrue(StaticResource.isStatic(path));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {"/rest/products/search", "/api/Users", "/", "/rest/v1.2/login", "/ftp/file.md"})
    void shouldRejectDynamicPath(String path) {
      assertFalse(StaticResource.isStatic(path));
    }

    @Test
    void shouldRejectDotInDirectoryName() {
      assertFalse(StaticResource.isStatic("/assets.js/data"));
    }

    @Test
    void shouldRejectNull() {
      assertFalse(StaticResource.isStatic(null));
    }
  }
}
