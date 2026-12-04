package wallhex.crawler.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class FormFieldTest {

  private static final FieldConstraints NO_CONSTRAINTS =
      new FieldConstraints(null, null, null, null, null, null);

  private static FormField field(String name, String type, List<String> options) {
    return new FormField(name, type, false, null, NO_CONSTRAINTS, options);
  }

  @Nested
  class Validation {

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldRejectBlankName(String name) {
      assertThrows(IllegalArgumentException.class, () -> field(name, "text", List.of()));
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldRejectBlankType(String type) {
      assertThrows(IllegalArgumentException.class, () -> field("q", type, List.of()));
    }

    @Test
    void shouldRejectNullConstraints() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new FormField("q", "text", false, null, null, List.of()));
    }

    @Test
    void shouldRejectNullOptions() {
      assertThrows(IllegalArgumentException.class, () -> field("q", "text", null));
    }

    @Test
    void shouldAcceptNullValue() {
      assertNull(field("q", "text", List.of()).value());
    }
  }

  @Nested
  class Options {

    @Test
    void shouldAcceptEmptyOptions() {
      assertTrue(field("q", "text", List.of()).options().isEmpty());
    }

    @Test
    void shouldCopyOptionsDefensively() {
      var source = new ArrayList<>(List.of("user"));
      var field = field("role", "select", source);

      source.add("admin");

      assertEquals(List.of("user"), field.options());
    }

    @Test
    void shouldExposeImmutableOptions() {
      var field = field("role", "select", List.of("user"));

      assertThrows(UnsupportedOperationException.class, () -> field.options().add("admin"));
    }
  }
}
