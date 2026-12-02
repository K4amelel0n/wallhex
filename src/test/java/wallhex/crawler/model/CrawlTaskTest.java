package wallhex.crawler.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.graph.StateFingerprint;

class CrawlTaskTest {

  private static final StateFingerprint HOME =
      new StateFingerprint("https://example.com/home", Set.of("#menu"));
  private static final StateFingerprint PRODUCTS =
      new StateFingerprint("https://example.com/products", Set.of("#item"));

  private static CrawlTask task(
      StateFingerprint source, String selector, String identityKey, int depth) {
    return new CrawlTask(source, new ElementTarget(selector, identityKey, ""), depth);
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
    void shouldDifferBySourceState() {
      assertNotEquals(task(HOME, "#a", "a", 1).key(), task(PRODUCTS, "#a", "a", 1).key());
    }
  }
}
