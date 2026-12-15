package wallhex.engine.http;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.model.InsertionPoint;

final class MutationApplier {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  private MutationApplier() {}

  static CapturedRequest apply(CapturedRequest request, Mutation mutation) {
    CapturedRequest target =
        mutation.point() == null ? request : setPoint(request, mutation.point(), mutation.value());
    Map<String, String> headers = new HashMap<>(target.headers());
    mutation.removedHeaders().forEach(name -> headers.remove(name.toLowerCase(Locale.ROOT)));
    mutation
        .addedHeaders()
        .forEach((name, value) -> headers.put(name.toLowerCase(Locale.ROOT), value));
    String method = mutation.method() == null ? target.method() : mutation.method();
    return new CapturedRequest(
        UrlParts.split(target.url()).join(), method, target.body(), target.resourceType(), headers);
  }

  private static CapturedRequest setPoint(
      CapturedRequest request, InsertionPoint point, String value) {
    UrlParts url = UrlParts.split(request.url());
    String name = point.name();
    String body = request.body();
    Map<String, String> headers = request.headers();
    return switch (point.location()) {
      case PATH -> withUrl(request, url.withPath(setPathSegment(url.path(), name, value)));
      case QUERY -> withUrl(request, url.withQuery(setPair(url.query(), name, value)));
      case FORM -> withBody(request, setPair(body, name, value));
      case JSON -> withBody(request, setJsonLeaf(body, name, value));
      case HEADER -> withHeader(request, existingHeader(headers, name), value);
      case COOKIE -> withHeader(request, "cookie", setCookie(headers.get("cookie"), name, value));
    };
  }

  private static CapturedRequest withUrl(CapturedRequest request, UrlParts url) {
    return new CapturedRequest(
        url.join(), request.method(), request.body(), request.resourceType(), request.headers());
  }

  private static CapturedRequest withBody(CapturedRequest request, String body) {
    return new CapturedRequest(
        request.url(), request.method(), body, request.resourceType(), request.headers());
  }

  private static CapturedRequest withHeader(CapturedRequest request, String name, String value) {
    Map<String, String> headers = new HashMap<>(request.headers());
    headers.put(name, value);
    return new CapturedRequest(
        request.url(), request.method(), request.body(), request.resourceType(), headers);
  }

  private static String setPathSegment(String path, String name, String value) {
    int target = Integer.parseInt(name);
    String[] segments = path.split("/", -1);
    int index = 0;
    for (int i = 0; i < segments.length; i++) {
      if (!segments[i].isEmpty()) {
        if (index == target) {
          segments[i] = encode(value).replace("+", "%20");
          return String.join("/", segments);
        }
        index++;
      }
    }
    throw notFound("path segment", name);
  }

  private static String setPair(String encoded, String name, String value) {
    if (encoded == null) {
      throw notFound("parameter", name);
    }
    String[] pairs = encoded.split("&", -1);
    boolean found = false;
    for (int i = 0; i < pairs.length; i++) {
      String rawName = pairs[i].split("=", 2)[0];
      if (URLDecoder.decode(rawName, StandardCharsets.UTF_8).equals(name)) {
        pairs[i] = rawName + "=" + encode(value);
        found = true;
      }
    }
    if (!found) {
      throw notFound("parameter", name);
    }
    return String.join("&", pairs);
  }

  private static String setJsonLeaf(String body, String name, String value) {
    JsonNode root;
    try {
      root = MAPPER.readTree(body == null ? "" : body);
    } catch (JacksonException e) {
      throw notFound("JSON field", name);
    }
    if (!replaceJsonLeaf(root, "", name, value)) {
      throw notFound("JSON field", name);
    }
    return MAPPER.writeValueAsString(root);
  }

  private static boolean replaceJsonLeaf(JsonNode node, String path, String name, String value) {
    if (node instanceof ObjectNode object) {
      for (String key : object.propertyNames()) {
        String childPath = path.isEmpty() ? key : path + "." + key;
        JsonNode child = object.get(key);
        if (child.isContainer()) {
          if (replaceJsonLeaf(child, childPath, name, value)) {
            return true;
          }
        } else if (childPath.equals(name)) {
          object.put(key, value);
          return true;
        }
      }
    } else if (node instanceof ArrayNode array) {
      for (int i = 0; i < array.size(); i++) {
        String childPath = path + "[" + i + "]";
        JsonNode child = array.get(i);
        if (child.isContainer()) {
          if (replaceJsonLeaf(child, childPath, name, value)) {
            return true;
          }
        } else if (childPath.equals(name)) {
          array.set(i, value);
          return true;
        }
      }
    }
    return false;
  }

  private static String existingHeader(Map<String, String> headers, String name) {
    String key = name.toLowerCase(Locale.ROOT);
    if (!headers.containsKey(key)) {
      throw notFound("header", name);
    }
    return key;
  }

  private static String setCookie(String cookie, String name, String value) {
    if (cookie == null) {
      throw notFound("cookie", name);
    }
    List<String> pairs = new ArrayList<>();
    boolean found = false;
    for (String pair : cookie.split(";")) {
      String stripped = pair.strip();
      if (stripped.split("=", 2)[0].equals(name)) {
        pairs.add(name + "=" + value);
        found = true;
      } else {
        pairs.add(stripped);
      }
    }
    if (!found) {
      throw notFound("cookie", name);
    }
    return String.join("; ", pairs);
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private static IllegalArgumentException notFound(String kind, String name) {
    return new IllegalArgumentException(kind + " not found in request: " + name);
  }

  private record UrlParts(String origin, String path, String query) {

    static UrlParts split(String url) {
      int hash = url.indexOf('#');
      String withoutFragment = hash < 0 ? url : url.substring(0, hash);
      int queryStart = withoutFragment.indexOf('?');
      String beforeQuery =
          queryStart < 0 ? withoutFragment : withoutFragment.substring(0, queryStart);
      String query = queryStart < 0 ? null : withoutFragment.substring(queryStart + 1);
      int scheme = beforeQuery.indexOf("://");
      int pathStart = scheme < 0 ? 0 : beforeQuery.indexOf('/', scheme + 3);
      if (pathStart < 0) {
        return new UrlParts(beforeQuery, "", query);
      }
      return new UrlParts(
          beforeQuery.substring(0, pathStart), beforeQuery.substring(pathStart), query);
    }

    UrlParts withPath(String newPath) {
      return new UrlParts(origin, newPath, query);
    }

    UrlParts withQuery(String newQuery) {
      return new UrlParts(origin, path, newQuery);
    }

    String join() {
      return origin + path + (query == null ? "" : "?" + query);
    }
  }
}
