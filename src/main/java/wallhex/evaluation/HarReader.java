package wallhex.evaluation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.capture.CapturedResponse;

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
              headersOf(request.path("headers")),
              responseOf(entry),
              startedAtOf(entry)));
    }
    return requests;
  }

  private static Instant startedAtOf(JsonNode entry) {
    String text = entry.path("startedDateTime").asString("");
    if (text.isBlank()) {
      return null;
    }
    try {
      return OffsetDateTime.parse(text).toInstant();
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  private static CapturedResponse responseOf(JsonNode entry) {
    JsonNode response = entry.path("response");
    int status = response.path("status").asInt(0);
    if (status == 0) {
      return null;
    }
    return new CapturedResponse(
        status,
        headersOf(response.path("headers")),
        lengthOf(response),
        entry.path("time").asDouble(-1));
  }

  private static long lengthOf(JsonNode response) {
    long contentSize = response.path("content").path("size").asLong(-1);
    return contentSize >= 0 ? contentSize : response.path("bodySize").asLong(-1);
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
