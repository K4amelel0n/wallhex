package wallhex.crawler.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.model.ElementTarget;

class StateFingerprintTest {

  private static final String HOME = "https://example.com/home";

  private static ElementTarget target(String selector) {
    return new ElementTarget(selector, "", "");
  }

  @Nested
  class Equality {

    @Test
    void shouldIgnoreElementOrder() {
      var first = new StateFingerprint(HOME, List.of(target("#menu"), target("#cart")));
      var second = new StateFingerprint(HOME, List.of(target("#cart"), target("#menu")));

      assertEquals(first, second);
      assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldIgnoreDuplicateSelectors() {
      var once = new StateFingerprint(HOME, List.of(target("#menu")));
      var twice = new StateFingerprint(HOME, List.of(target("#menu"), target("#menu")));

      assertEquals(once, twice);
    }

    @Test
    void shouldIgnoreQueryValues() {
      var first = new StateFingerprint(HOME + "?id=1", List.of(target("#menu")));
      var second = new StateFingerprint(HOME + "?id=2", List.of(target("#menu")));

      assertEquals(first, second);
      assertEquals(first.hashCode(), second.hashCode());
    }
  }

  @Nested
  class Difference {

    @Test
    void shouldDifferWhenSelectorIsAdded() {
      var closed = new StateFingerprint(HOME, List.of(target("#menu")));
      var open = new StateFingerprint(HOME, List.of(target("#menu"), target("#menu-item")));

      assertNotEquals(closed, open);
    }

    @Test
    void shouldDifferWhenSelectorIsReplaced() {
      var first = new StateFingerprint(HOME, List.of(target("#menu")));
      var second = new StateFingerprint(HOME, List.of(target("#cart")));

      assertNotEquals(first, second);
    }

    @Test
    void shouldDifferWhenUrlDiffers() {
      var home = new StateFingerprint(HOME, List.of(target("#menu")));
      var cart = new StateFingerprint("https://example.com/cart", List.of(target("#menu")));

      assertNotEquals(home, cart);
    }

    @Test
    void shouldDifferWhenQueryParameterNamesDiffer() {
      var first = new StateFingerprint(HOME + "?page=1", List.of(target("#menu")));
      var second = new StateFingerprint(HOME + "?sort=asc", List.of(target("#menu")));

      assertNotEquals(first, second);
    }
  }

  @Nested
  class Immutability {

    @Test
    void shouldNotChangeWhenSourceSetIsModified() {
      var source = new HashSet<>(Set.of("#menu"));
      var fingerprint = new StateFingerprint(HOME, source);
      var expected = new StateFingerprint(HOME, Set.of("#menu"));

      source.add("#cart");

      assertEquals(expected, fingerprint);
      assertEquals(expected.hashCode(), fingerprint.hashCode());
    }
  }
}
