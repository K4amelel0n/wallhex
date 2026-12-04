package wallhex.crawler.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class FormTargetTest {

  private static final String ACTION = "https://example.com/login";
  private static final String URLENCODED = "application/x-www-form-urlencoded";

  private static FormField field(String name) {
    return new FormField(
        name,
        "text",
        false,
        null,
        new FieldConstraints(null, null, null, null, null, null),
        List.of());
  }

  @Nested
  class Validation {

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldRejectBlankAction(String action) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new FormTarget(action, "post", URLENCODED, List.of()));
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldRejectBlankMethod(String method) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new FormTarget(ACTION, method, URLENCODED, List.of()));
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldAcceptBlankEnctype(String enctype) {
      assertEquals(enctype, new FormTarget(ACTION, "post", enctype, List.of()).enctype());
    }

    @Test
    void shouldRejectNullFields() {
      assertThrows(
          IllegalArgumentException.class, () -> new FormTarget(ACTION, "post", URLENCODED, null));
    }
  }

  @Nested
  class Fields {

    @Test
    void shouldAcceptEmptyFields() {
      assertTrue(new FormTarget(ACTION, "post", URLENCODED, List.of()).fields().isEmpty());
    }

    @Test
    void shouldCopyFieldsDefensively() {
      var source = new ArrayList<>(List.of(field("email")));
      var form = new FormTarget(ACTION, "post", URLENCODED, source);

      source.add(field("password"));

      assertEquals(1, form.fields().size());
    }

    @Test
    void shouldExposeImmutableFields() {
      var form = new FormTarget(ACTION, "post", URLENCODED, List.of(field("email")));

      assertThrows(UnsupportedOperationException.class, () -> form.fields().add(field("x")));
    }
  }
}
