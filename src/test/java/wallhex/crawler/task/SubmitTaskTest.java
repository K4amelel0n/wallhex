package wallhex.crawler.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.form.FieldConstraints;
import wallhex.crawler.form.FormField;
import wallhex.crawler.form.FormTarget;

class SubmitTaskTest {

  private static final String HOME = "https://example.com/home";
  private static final String PRODUCTS = "https://example.com/products";
  private static final FieldConstraints NONE =
      new FieldConstraints(null, null, null, null, null, null);

  private static FormTarget form(String action, String selector) {
    var field = new FormField("q", "text", false, null, NONE, List.of());
    return new FormTarget(action, "post", "", List.of(field), selector, null);
  }

  private static SubmitTask task(String pageUrl, FormTarget form, int depth) {
    return new SubmitTask(pageUrl, form, null, depth);
  }

  @Nested
  class Validation {

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldRejectBlankPageUrl(String pageUrl) {
      var form = form("https://example.com/search", "#f");

      assertThrows(IllegalArgumentException.class, () -> new SubmitTask(pageUrl, form, null, 1));
    }

    @Test
    void shouldRejectNullForm() {
      assertThrows(IllegalArgumentException.class, () -> new SubmitTask(HOME, null, null, 1));
    }

    @Test
    void shouldRejectFormWithoutSelector() {
      var form = form("https://example.com/search", null);

      assertThrows(IllegalArgumentException.class, () -> new SubmitTask(HOME, form, null, 1));
    }

    @Test
    void shouldAcceptMissingRevealingClick() {
      var task = task(HOME, form("https://example.com/search", "#f"), 1);

      assertNull(task.revealedBy());
    }
  }

  @Nested
  class Key {

    private final FormTarget search = form("https://example.com/search", "#f");

    @Test
    void shouldHaveSubmitKind() {
      assertEquals(TaskKind.SUBMIT, task(HOME, search, 1).key().kind());
    }

    @Test
    void shouldIgnorePageUrl() {
      assertEquals(task(HOME, search, 1).key(), task(PRODUCTS, search, 1).key());
    }

    @Test
    void shouldIgnoreDepth() {
      assertEquals(task(HOME, search, 1).key(), task(HOME, search, 3).key());
    }

    @Test
    void shouldIgnoreSelector() {
      var moved = form("https://example.com/search", "#other");

      assertEquals(task(HOME, search, 1).key(), task(HOME, moved, 1).key());
    }

    @Test
    void shouldDifferByAction() {
      var other = form("https://example.com/login", "#f");

      assertNotEquals(task(HOME, search, 1).key(), task(HOME, other, 1).key());
    }
  }
}
