package wallhex.evaluation;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class VectorExtractor {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  private static final Pattern ONLY_DIGITS = Pattern.compile("\\d+");

  private VectorExtractor() {}

  public static ExtractedRequest extract(String method, String url, String body) {
    if (method == null || method.isBlank()) {
      throw new IllegalArgumentException("method must not be blank");
    }
    if (url == null || url.isBlank()) {
      throw new IllegalArgumentException("url must not be blank");
    }

    String withoutFragment = stripFragment(url);
    int queryStart = withoutFragment.indexOf('?');
    String beforeQuery =
        queryStart < 0 ? withoutFragment : withoutFragment.substring(0, queryStart);
    String query = queryStart < 0 ? "" : withoutFragment.substring(queryStart + 1);

    Endpoint endpoint =
        new Endpoint(method.toUpperCase(Locale.ROOT), normalizePath(pathOf(beforeQuery)));

    Set<AttackVector> vectors = new LinkedHashSet<>();
    formNames(query)
        .forEach(name -> vectors.add(new AttackVector(endpoint, VectorLocation.QUERY, name)));
    bodyNames(body)
        .forEach(name -> vectors.add(new AttackVector(endpoint, VectorLocation.BODY, name)));
    return new ExtractedRequest(endpoint, vectors);
  }

  private static String stripFragment(String url) {
    int hash = url.indexOf('#');
    return hash < 0 ? url : url.substring(0, hash);
  }

  private static String pathOf(String urlWithoutQuery) {
    int scheme = urlWithoutQuery.indexOf("://");
    if (scheme < 0) {
      return urlWithoutQuery;
    }
    int pathStart = urlWithoutQuery.indexOf('/', scheme + 3);
    return pathStart < 0 ? "/" : urlWithoutQuery.substring(pathStart);
  }

  static String normalizePath(String path) {
    String segments =
        Stream.of(path.split("/", -1))
            .filter(segment -> !segment.isEmpty())
            .map(segment -> ONLY_DIGITS.matcher(segment).matches() ? "{id}" : segment)
            .collect(Collectors.joining("/"));
    return "/" + segments;
  }

  private static Collection<String> bodyNames(String body) {
    if (body == null || body.isBlank()) {
      return Set.of();
    }
    String trimmed = body.strip();
    if (trimmed.startsWith("{")) {
      return jsonNames(trimmed);
    }
    if (looksFormEncoded(trimmed)) {
      return formNames(trimmed);
    }
    return Set.of();
  }

  private static Collection<String> jsonNames(String json) {
    try {
      JsonNode root = MAPPER.readTree(json);
      return root.isObject() ? Set.copyOf(root.propertyNames()) : Set.of();
    } catch (JacksonException e) {
      return Set.of();
    }
  }

  private static boolean looksFormEncoded(String body) {
    return body.indexOf('=') >= 0 && body.indexOf('\n') < 0 && body.indexOf('\r') < 0;
  }

  private static Collection<String> formNames(String encoded) {
    return Stream.of(encoded.split("&"))
        .map(pair -> pair.split("=", 2)[0])
        .map(VectorExtractor::decode)
        .filter(name -> !name.isBlank())
        .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  private static String decode(String name) {
    try {
      return URLDecoder.decode(name, StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      return name;
    }
  }
}
