package wallhex.evaluation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import tools.jackson.dataformat.yaml.YAMLMapper;

public record GroundTruth(List<GroundTruthEntry> entries) {

  private static final YAMLMapper MAPPER = YAMLMapper.builder().build();

  public GroundTruth {
    entries = entries == null ? List.of() : List.copyOf(entries);
  }

  public static GroundTruth read(Path file) {
    try {
      GroundTruth truth = MAPPER.readValue(Files.readString(file), GroundTruth.class);
      return truth == null ? new GroundTruth(List.of()) : truth;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
