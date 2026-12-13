package wallhex.engine.rules.cookies;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import wallhex.engine.http.Exchange;

record SetCookie(String name, Map<String, String> attributes, String header) {

  SetCookie {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(header, "header");
    attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
  }

  static List<SetCookie> live(Exchange.Response response) {
    return response.headers().getOrDefault("set-cookie", List.of()).stream()
        .map(SetCookie::parse)
        .flatMap(Optional::stream)
        .filter(cookie -> !cookie.isExpired(Instant.now()))
        .toList();
  }

  static Optional<SetCookie> parse(String header) {
    String[] parts = header.split(";");
    int equals = parts[0].indexOf('=');
    if (equals < 0) {
      return Optional.empty();
    }
    String name = parts[0].substring(0, equals).trim();
    if (name.isEmpty()) {
      return Optional.empty();
    }
    Map<String, String> attributes = new HashMap<>();
    for (int i = 1; i < parts.length; i++) {
      String part = parts[i];
      int separator = part.indexOf('=');
      String key = separator < 0 ? part : part.substring(0, separator);
      String value = separator < 0 ? "" : part.substring(separator + 1);
      if (!key.isBlank()) {
        attributes.put(key.trim().toLowerCase(Locale.ROOT), value.trim());
      }
    }
    return Optional.of(new SetCookie(name, attributes, header.trim()));
  }

  boolean has(String attribute) {
    return attributes.containsKey(attribute.toLowerCase(Locale.ROOT));
  }

  Optional<String> attribute(String attribute) {
    return Optional.ofNullable(attributes.get(attribute.toLowerCase(Locale.ROOT)));
  }

  boolean isExpired(Instant now) {
    Optional<String> maxAge = attribute("max-age");
    if (maxAge.isPresent()) {
      return maxAgeExpired(maxAge.get());
    }
    return attribute("expires").flatMap(SetCookie::parseDate).map(now::isAfter).orElse(false);
  }

  private static boolean maxAgeExpired(String value) {
    try {
      return Long.parseLong(value) <= 0;
    } catch (NumberFormatException e) {
      return false;
    }
  }

  private static Optional<Instant> parseDate(String value) {
    try {
      return Optional.of(
          ZonedDateTime.parse(value.replace('-', ' '), DateTimeFormatter.RFC_1123_DATE_TIME)
              .toInstant());
    } catch (DateTimeParseException e) {
      return Optional.empty();
    }
  }
}
