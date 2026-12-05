package wallhex.evaluation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import wallhex.crawler.model.CapturedRequest;

public final class HarReader {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  private static final String UNKNOWN_RESOURCE_TYPE = "";

  private HarReader() {}

  public static List<CapturedRequest> read(Path harFile) throws IOException {
    JsonNode entries = MAPPER.readTree(Files.readString(harFile)).path("log").path("entries");
    List<CapturedRequest> requests = new ArrayList<>();
    for (JsonNode entry : entries) {
      JsonNode request = entry.path("request");
      String method = request.path("method").asString("");
      String url = request.path("url").asString("");
      if (method.isBlank() || url.isBlank()) {
        continue;
      }
      requests.add(
          new CapturedRequest(
              url,
              method,
              bodyOf(request.path("postData")),
              UNKNOWN_RESOURCE_TYPE,
              headersOf(request.path("headers"))));
    }
    return requests;
  }

  private static Map<String, String> headersOf(JsonNode headers) {
    Map<String, String> result = new LinkedHashMap<>();
    for (JsonNode header : headers) {
      String name = header.path("name").asString("").toLowerCase(Locale.ROOT);
      if (!name.isBlank()) {
        result.merge(name, header.path("value").asString(""), (a, b) -> a + ", " + b);
      }
    }
    return result;
  }

  private static String bodyOf(JsonNode postData) {
    String text = postData.path("text").asString("");
    if (!text.isBlank()) {
      return text;
    }
    StringJoiner joined = new StringJoiner("&");
    for (JsonNode param : postData.path("params")) {
      String name = param.path("name").asString("");
      if (!name.isBlank()) {
        joined.add(name + "=" + param.path("value").asString(""));
      }
    }
    return joined.toString();
  }
}
