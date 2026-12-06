package wallhex.crawler.form;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import wallhex.crawler.model.FieldConstraints;
import wallhex.crawler.model.FormField;
import wallhex.crawler.model.FormTarget;

class FormValueGeneratorTest {

  private static final FieldConstraints NONE =
      new FieldConstraints(null, null, null, null, null, null);

  private static FormField field(
      String type, String value, FieldConstraints constraints, List<String> options) {
    return new FormField("f", type, false, value, constraints, options);
  }

  private static Map<String, String> generate(FormField... fields) {
    var form =
        new FormTarget(
            "https://example.com/x",
            "post",
            "application/x-www-form-urlencoded",
            List.of(fields),
            null,
            null);
    return FormValueGenerator.generate(form);
  }

  private static String valueOf(FormField field) {
    return generate(field).get("f");
  }

  private static FieldConstraints min(String min) {
    return new FieldConstraints(min, null, null, null, null, null);
  }

  private static FieldConstraints max(String max) {
    return new FieldConstraints(null, max, null, null, null, null);
  }

  private static FieldConstraints length(Integer minLength, Integer maxLength) {
    return new FieldConstraints(null, null, null, null, minLength, maxLength);
  }

  private static FieldConstraints pattern(String pattern) {
    return new FieldConstraints(null, null, null, pattern, null, null);
  }

  @Nested
  class DefaultValue {

    @Test
    void shouldKeepHiddenValue() {
      assertEquals("a1b2", valueOf(field("hidden", "a1b2", NONE, List.of())));
    }

    @Test
    void shouldKeepPrefilledValue() {
      assertEquals("john", valueOf(field("text", "john", NONE, List.of())));
    }

    @Test
    void shouldIgnoreBlankDefaultValue() {
      assertEquals("test", valueOf(field("text", " ", NONE, List.of())));
    }

    @Test
    void shouldLeaveOutHiddenWithoutValue() {
      assertFalse(generate(field("hidden", null, NONE, List.of())).containsKey("f"));
    }
  }

  @Nested
  class FixedValueByType {

    @ParameterizedTest(name = "{0}")
    @CsvSource({
      "text,test",
      "search,test",
      "textarea,test",
      "password,Passw0rd!",
      "email,test@example.com",
      "url,https://example.com",
      "tel,123456789",
      "color,#000000",
      "number,1",
      "range,1",
      "date,2024-01-15",
      "month,2024-01",
      "week,2024-W03",
      "time,12:00",
      "datetime-local,2024-01-15T12:00"
    })
    void shouldUseOneValuePerType(String type, String expected) {
      assertEquals(expected, valueOf(field(type, null, NONE, List.of())));
    }

    @Test
    void shouldLeaveOutFile() {
      assertFalse(generate(field("file", null, NONE, List.of())).containsKey("f"));
    }

    @Test
    void shouldFillOptionalAndRequiredFieldsAlike() {
      var required = new FormField("f", "text", true, null, NONE, List.of());

      assertEquals("test", FormValueGenerator.generate(formOf(required)).get("f"));
    }

    private FormTarget formOf(FormField field) {
      return new FormTarget("https://example.com/x", "post", "", List.of(field), null, null);
    }
  }

  @Nested
  class Length {

    @Test
    void shouldPadToMinLength() {
      assertEquals("testaaaa", valueOf(field("text", null, length(8, null), List.of())));
    }

    @Test
    void shouldTruncateToMaxLength() {
      assertEquals("te", valueOf(field("text", null, length(null, 2), List.of())));
    }

    @Test
    void shouldPadPassword() {
      assertTrue(valueOf(field("password", null, length(12, null), List.of())).length() >= 12);
    }

    @Test
    void shouldAllowEmptyValueForZeroMaxLength() {
      assertEquals("", valueOf(field("text", null, length(null, 0), List.of())));
    }
  }

  @Nested
  class Bounds {

    @Test
    void shouldUseMinForNumber() {
      assertEquals("10", valueOf(field("number", null, min("10"), List.of())));
    }

    @Test
    void shouldUseMinForDate() {
      assertEquals("2030-05-01", valueOf(field("date", null, min("2030-05-01"), List.of())));
    }

    @Test
    void shouldUseMaxWhenOnlyMaxBelowDefault() {
      assertEquals("-5", valueOf(field("number", null, max("-5"), List.of())));
    }

    @Test
    void shouldKeepDefaultWhenMaxAllowsIt() {
      assertEquals("1", valueOf(field("number", null, max("100"), List.of())));
    }

    @Test
    void shouldFallBackWhenMaxIsNotANumber() {
      assertEquals("1", valueOf(field("number", null, max("abc"), List.of())));
    }
  }

  @Nested
  class Choice {

    @Test
    void shouldPickFirstNonBlankSelectOption() {
      assertEquals("user", valueOf(field("select", null, NONE, List.of("", "user", "admin"))));
    }

    @Test
    void shouldKeepSelectedSelectOption() {
      assertEquals("admin", valueOf(field("select", "admin", NONE, List.of("", "user", "admin"))));
    }

    @Test
    void shouldIgnoreSelectedValueMissingFromOptions() {
      assertEquals("user", valueOf(field("select", "gone", NONE, List.of("user"))));
    }

    @Test
    void shouldLeaveOutSelectWithoutUsableOption() {
      assertFalse(generate(field("select", null, NONE, List.of("", " "))).containsKey("f"));
    }

    @Test
    void shouldPickFirstRadioOption() {
      assertEquals("m", valueOf(field("radio", null, NONE, List.of("m", "f"))));
    }

    @Test
    void shouldKeepCheckedRadio() {
      assertEquals("f", valueOf(field("radio", "f", NONE, List.of("m", "f"))));
    }

    @Test
    void shouldCheckFirstCheckboxOption() {
      assertEquals("on", valueOf(field("checkbox", null, NONE, List.of("on"))));
    }
  }

  @Nested
  class Pattern {

    @Test
    void shouldLeaveOutFieldWithPatternAndNoDefault() {
      assertFalse(
          generate(field("text", null, pattern("[A-Z]{3}[0-9]{2}"), List.of())).containsKey("f"));
    }

    @Test
    void shouldKeepDefaultOfFieldWithPattern() {
      assertEquals(
          "ABC12", valueOf(field("text", "ABC12", pattern("[A-Z]{3}[0-9]{2}"), List.of())));
    }
  }

  @Nested
  class Form {

    @Test
    void shouldReturnValuePerFieldName() {
      var user = new FormField("user", "text", true, null, NONE, List.of());
      var token = new FormField("csrf", "hidden", false, "a1b2", NONE, List.of());

      var values =
          FormValueGenerator.generate(
              new FormTarget(
                  "https://example.com/x", "post", "", List.of(user, token), null, null));

      assertEquals(Map.of("user", "test", "csrf", "a1b2"), values);
    }

    @Test
    void shouldReturnEmptyMapForFormWithoutFields() {
      assertTrue(generate().isEmpty());
    }
  }
}
