package wallhex.evaluation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class Score {

  private static final String USAGE =
      "Usage: Score <ground-truth.yaml> <findings.json> <report.txt> <scheme>";

  private Score() {}

  public static void main(String[] args) {
    if (args.length != 4) {
      System.err.println(USAGE);
      System.exit(2);
      return;
    }
    GroundTruth truth = GroundTruth.read(Path.of(args[0]));
    List<ReportedFinding> findings = WallhexFindingsReader.read(Path.of(args[1]));
    Path reportFile = Path.of(args[2]);
    String report = GroundTruthScore.of(truth, findings, args[3]).report();

    System.out.println(report);
    writeReport(reportFile, report);
    System.out.println("Score saved to " + reportFile);
  }

  private static void writeReport(Path file, String report) {
    try {
      Path parent = file.toAbsolutePath().getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      Files.writeString(file, report);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
