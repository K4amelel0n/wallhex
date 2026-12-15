package wallhex.engine.rules;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

enum ReflectionContext {
  SCRIPT("script", List.of("%s</script>", "%s\"")),
  ATTRIBUTE_DOUBLE_QUOTED("attribute (\")", List.of("%s\"")),
  ATTRIBUTE_SINGLE_QUOTED("attribute (')", List.of("%s'")),
  TEXT("HTML text", List.of("<%s>"));

  private final String label;
  private final List<String> payloadTemplates;

  ReflectionContext(String label, List<String> payloadTemplates) {
    this.label = label;
    this.payloadTemplates = payloadTemplates;
  }

  String label() {
    return label;
  }

  List<String> payloads(String token) {
    return payloadTemplates.stream().map(template -> template.formatted(token)).toList();
  }

  static Set<ReflectionContext> find(String body, String token) {
    String html = body.toLowerCase(Locale.ROOT);
    String marker = token.toLowerCase(Locale.ROOT);
    Set<ReflectionContext> contexts = EnumSet.noneOf(ReflectionContext.class);
    int index = html.indexOf(marker);
    while (index >= 0) {
      at(html, index).ifPresent(contexts::add);
      index = html.indexOf(marker, index + marker.length());
    }
    return contexts;
  }

  private static Optional<ReflectionContext> at(String html, int index) {
    String before = html.substring(0, index);
    if (isInsideScriptBody(before)) {
      return Optional.of(SCRIPT);
    }
    if (before.lastIndexOf('<') > before.lastIndexOf('>')) {
      return attribute(before);
    }
    return Optional.of(TEXT);
  }

  private static boolean isInsideScriptBody(String before) {
    int openTag = before.lastIndexOf("<script");
    if (openTag <= before.lastIndexOf("</script")) {
      return false;
    }
    return before.indexOf('>', openTag) >= 0;
  }

  private static Optional<ReflectionContext> attribute(String before) {
    if (before.endsWith("\"")) {
      return Optional.of(ATTRIBUTE_DOUBLE_QUOTED);
    }
    if (before.endsWith("'")) {
      return Optional.of(ATTRIBUTE_SINGLE_QUOTED);
    }
    return Optional.empty();
  }
}
