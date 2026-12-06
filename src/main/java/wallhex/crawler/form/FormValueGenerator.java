package wallhex.crawler.form;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import wallhex.crawler.model.FormField;
import wallhex.crawler.model.FormTarget;

public final class FormValueGenerator {

  private static final String TEXT = "test";

  private static final Map<String, String> FIXED_BY_TYPE =
      Map.ofEntries(
          Map.entry("text", TEXT),
          Map.entry("search", TEXT),
          Map.entry("textarea", TEXT),
          Map.entry("password", "Passw0rd!"),
          Map.entry("email", "test@example.com"),
          Map.entry("url", "https://example.com"),
          Map.entry("tel", "123456789"),
          Map.entry("color", "#000000"),
          Map.entry("number", "1"),
          Map.entry("range", "1"),
          Map.entry("date", "2024-01-15"),
          Map.entry("month", "2024-01"),
          Map.entry("week", "2024-W03"),
          Map.entry("time", "12:00"),
          Map.entry("datetime-local", "2024-01-15T12:00"));

  private static final Set<String> CHOICE_TYPES = Set.of("select", "radio", "checkbox");
  private static final Set<String> LENGTH_TYPES =
      Set.of("text", "search", "textarea", "password", "tel");
  private static final Set<String> MIN_TYPES =
      Set.of("number", "range", "date", "month", "week", "time", "datetime-local");
  private static final Set<String> NUMERIC_TYPES = Set.of("number", "range");
  private static final Set<String> NO_VALUE_TYPES = Set.of("hidden", "file");

  private FormValueGenerator() {}

  public static Map<String, String> generate(FormTarget form) {
    Map<String, String> values = new LinkedHashMap<>();
    for (FormField field : form.fields()) {
      String value = valueFor(field);
      if (value != null) {
        values.put(field.name(), value);
      }
    }
    return Collections.unmodifiableMap(values);
  }

  private static String valueFor(FormField field) {
    if (CHOICE_TYPES.contains(field.type())) {
      return chooseOption(field);
    }
    if (hasText(field.value())) {
      return field.value();
    }
    if (field.constraints().pattern() != null || NO_VALUE_TYPES.contains(field.type())) {
      return null;
    }
    String fixed = FIXED_BY_TYPE.getOrDefault(field.type(), TEXT);
    if (MIN_TYPES.contains(field.type())) {
      return bounded(field, fixed);
    }
    if (LENGTH_TYPES.contains(field.type())) {
      return sized(field, fixed);
    }
    return fixed;
  }

  private static String chooseOption(FormField field) {
    if (hasText(field.value()) && field.options().contains(field.value())) {
      return field.value();
    }
    return field.options().stream().filter(FormValueGenerator::hasText).findFirst().orElse(null);
  }

  private static String bounded(FormField field, String fixed) {
    String min = field.constraints().min();
    if (hasText(min)) {
      return min;
    }
    String max = field.constraints().max();
    if (NUMERIC_TYPES.contains(field.type()) && hasText(max) && isBelow(max, fixed)) {
      return max;
    }
    return fixed;
  }

  private static boolean isBelow(String max, String fixed) {
    try {
      return new BigDecimal(max.trim()).compareTo(new BigDecimal(fixed)) < 0;
    } catch (NumberFormatException e) {
      return false;
    }
  }

  private static String sized(FormField field, String fixed) {
    StringBuilder value = new StringBuilder(fixed);
    Integer minLength = field.constraints().minLength();
    Integer maxLength = field.constraints().maxLength();
    while (minLength != null && value.length() < minLength) {
      value.append('a');
    }
    if (maxLength != null && value.length() > maxLength) {
      value.setLength(maxLength);
    }
    return value.toString();
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }
}
