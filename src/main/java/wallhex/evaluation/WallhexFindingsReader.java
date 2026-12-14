package wallhex.evaluation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

public final class WallhexFindingsReader {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  private record Entry(String type, Location location) {}

  private record Location(
      String level, String host, String method, String path, String parameterIn, String name) {}

  private WallhexFindingsReader() {}

  public static List<ReportedFinding> read(Path file) {
    try {
      List<Entry> entries =
          MAPPER.readValue(Files.readString(file), new TypeReference<List<Entry>>() {});
      return entries.stream().map(WallhexFindingsReader::toFinding).toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static ReportedFinding toFinding(Entry entry) {
    Location location = entry.location();
    return new ReportedFinding(
        entry.type(),
        location.level(),
        location.host(),
        location.method(),
        location.path(),
        location.parameterIn(),
        location.name());
  }
}
