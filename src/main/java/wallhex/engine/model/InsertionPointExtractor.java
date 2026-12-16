package wallhex.engine.model;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import wallhex.crawler.capture.CapturedRequest;

public final class InsertionPointExtractor {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  private static final Set<String> SKIPPED_HEADERS =
      Set.of(
          "host", "content-length", "connection", "cookie", "if-none-match", "if-modified-since");

  private InsertionPointExtractor() {}

  public static List<InsertionPoint> extract(CapturedRequest request) {
    RequestUrl url = RequestUrl.parse(request.url());
    List<InsertionPoint> points = new ArrayList<>();
    addPathSegments(request, url.path(), points);
    addPairs(request, Location.QUERY, url.query(), points);
    addBody(request, points);
    addHeaders(request, points);
    addCookies(request, points);
    return List.copyOf(points);
  }

  private static void addPathSegments(
      CapturedRequest request, String path, List<InsertionPoint> points) {
    int index = 0;
    for (String segment : path.split("/")) {
      if (!segment.isEmpty()) {
        points.add(new InsertionPoint(request, Location.PATH, String.valueOf(index), segment));
        index++;
      }
    }
  }

  private static void addPairs(
      CapturedRequest request, Location location, String encoded, List<InsertionPoint> points) {
    List<InsertionPoint> pairs = new ArrayList<>();
    try {
      for (String pair : encoded.split("&")) {
        String[] parts = pair.split("=", 2);
        String name = decode(parts[0]);
        if (!name.isEmpty()) {
          String value = parts.length == 2 ? decode(parts[1]) : "";
          pairs.add(new InsertionPoint(request, location, name, value));
        }
      }
    } catch (IllegalArgumentException e) {
      return;
    }
    points.addAll(pairs);
  }

  private static String decode(String text) {
    return URLDecoder.decode(text, StandardCharsets.UTF_8);
  }

  private static void addBody(CapturedRequest request, List<InsertionPoint> points) {
    String body = request.body();
    String contentType = request.headers().get("content-type");
    if (body == null || body.isBlank() || contentType == null) {
      return;
    }
    String mediaType = contentType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
    if (mediaType.equals("application/x-www-form-urlencoded")) {
      addPairs(request, Location.FORM, body, points);
    } else if (mediaType.equals("application/json") || mediaType.endsWith("+json")) {
      addJson(request, body, points);
    }
  }

  private static void addJson(CapturedRequest request, String body, List<InsertionPoint> points) {
    JsonNode root;
    try {
      root = MAPPER.readTree(body);
    } catch (JacksonException e) {
      return;
    }
    if (root.isContainer()) {
      addJsonLeaves(request, "", root, points);
    }
  }

  private static void addJsonLeaves(
      CapturedRequest request, String name, JsonNode node, List<InsertionPoint> points) {
    if (node.isObject()) {
      for (Map.Entry<String, JsonNode> property : node.properties()) {
        String child = name.isEmpty() ? property.getKey() : name + "." + property.getKey();
        addJsonLeaves(request, child, property.getValue(), points);
      }
    } else if (node.isArray()) {
      for (int i = 0; i < node.size(); i++) {
        addJsonLeaves(request, name + "[" + i + "]", node.get(i), points);
      }
    } else {
      String value = node.isString() ? node.stringValue() : node.toString();
      points.add(new InsertionPoint(request, Location.JSON, name, value));
    }
  }

  private static void addHeaders(CapturedRequest request, List<InsertionPoint> points) {
    for (Map.Entry<String, String> header : new TreeMap<>(request.headers()).entrySet()) {
      String name = header.getKey();
      String lowerName = name.toLowerCase(Locale.ROOT);
      if (!SKIPPED_HEADERS.contains(lowerName) && !name.startsWith(":")) {
        points.add(new InsertionPoint(request, Location.HEADER, name, header.getValue()));
      }
    }
  }

  private static void addCookies(CapturedRequest request, List<InsertionPoint> points) {
    String cookie = request.headers().get("cookie");
    if (cookie == null) {
      return;
    }
    for (String pair : cookie.split(";")) {
      String[] parts = pair.strip().split("=", 2);
      if (parts.length == 2 && !parts[0].isEmpty()) {
        points.add(new InsertionPoint(request, Location.COOKIE, parts[0], parts[1]));
      }
    }
  }
}
