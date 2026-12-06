package wallhex.crawler.model;

import java.util.List;

public record FormField(
    String name,
    String type,
    boolean required,
    String value,
    FieldConstraints constraints,
    List<String> options) {

  public FormField {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("name must not be blank");
    }
    if (type == null || type.isBlank()) {
      throw new IllegalArgumentException("type must not be blank");
    }
    if (constraints == null) {
      throw new IllegalArgumentException("constraints must not be null");
    }
    if (options == null) {
      throw new IllegalArgumentException("options must not be null");
    }
    options = List.copyOf(options);
  }
}
