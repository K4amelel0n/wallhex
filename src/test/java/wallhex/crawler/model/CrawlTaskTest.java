package wallhex.crawler.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CrawlTaskTest {

  private static final String HOME = "https://example.com/home";
  private static final String PRODUCTS = "https://example.com/products";

  private static CrawlTask task(String pageUrl, String selector, String identityKey, int depth) {
    return new CrawlTask(pageUrl, new ElementTarget(selector, identityKey, ""), depth);
  }

  @Nested
  class Validation {

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldRejectBlankPageUrl(String pageUrl) {
      var action = new ElementTarget("#a", "a", "");

      assertThrows(IllegalArgumentException.class, () -> new CrawlTask(pageUrl, action, 1));
    }

    @Test
    void shouldRejectNullAction() {
      assertThrows(IllegalArgumentException.class, () -> new CrawlTask(HOME, null, 1));
    }
  }

  @Nested
  class Key {

    @Test
    void shouldIgnoreSelector() {
      assertEquals(task(HOME, "#a", "a", 1).key(), task(HOME, "#b", "a", 1).key());
    }

    @Test
    void shouldIgnoreDepth() {
      assertEquals(task(HOME, "#a", "a", 1).key(), task(HOME, "#a", "a", 3).key());
    }

    @Test
    void shouldDifferByIdentityKey() {
      assertNotEquals(task(HOME, "#a", "a", 1).key(), task(HOME, "#a", "b", 1).key());
    }

    @Test
    void shouldIgnorePageUrl() {
      assertEquals(task(HOME, "#a", "a", 1).key(), task(PRODUCTS, "#a", "a", 1).key());
    }
  }
}
