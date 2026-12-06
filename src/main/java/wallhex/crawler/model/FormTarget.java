package wallhex.crawler.model;

import java.util.List;

public record FormTarget(
    String action,
    String method,
    String enctype,
    List<FormField> fields,
    String selector,
    SubmitControl submit) {

  public FormTarget {
    if (action == null || action.isBlank()) {
      throw new IllegalArgumentException("action must not be blank");
    }
    if (method == null || method.isBlank()) {
      throw new IllegalArgumentException("method must not be blank");
    }
    if (fields == null) {
      throw new IllegalArgumentException("fields must not be null");
    }
    if (selector != null && selector.isBlank()) {
      throw new IllegalArgumentException("selector must not be blank");
    }
    fields = List.copyOf(fields);
  }
}
