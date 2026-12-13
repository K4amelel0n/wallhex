package wallhex.surface;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import tools.jackson.databind.json.JsonMapper;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.capture.PageRequest;
import wallhex.crawler.capture.TaskRequest;
import wallhex.crawler.result.CrawlResult;

public final class RequestsFile {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  private RequestsFile() {}

  public static List<CapturedRequest> requestsOf(CrawlResult result) {
    return Stream.concat(
            result.requests().stream().map(TaskRequest::request),
            result.pageRequests().stream().map(PageRequest::request))
        .toList();
  }

  public static void write(CrawlResult result, Path file) throws IOException {
    write(requestsOf(result), file);
  }

  public static void write(List<CapturedRequest> requests, Path file) throws IOException {
    Path parent = file.toAbsolutePath().getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }
    Files.writeString(file, MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(requests));
  }

  public static List<CapturedRequest> read(Path file) throws IOException {
    return List.of(MAPPER.readValue(Files.readString(file), CapturedRequest[].class));
  }
}
