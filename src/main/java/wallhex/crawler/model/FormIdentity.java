package wallhex.crawler.model;

import static wallhex.crawler.util.UrlNormalizer.normalizeUrl;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class FormIdentity {

  private static final String SEPARATOR = "|";

  private FormIdentity() {}

  public static String identityKey(FormTarget form) {
    String fields =
        form.fields().stream()
            .map(FormIdentity::describe)
            .sorted()
            .collect(Collectors.joining(SEPARATOR));
    return String.join(
        SEPARATOR, normalizeUrl(form.action()), form.method().toLowerCase(Locale.ROOT), fields);
  }

  private static String describe(FormField field) {
    List<String> options = field.options().stream().sorted(Comparator.naturalOrder()).toList();
    return field.name() + ":" + field.type() + options;
  }
}
