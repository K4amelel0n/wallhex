package wallhex.evaluation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import wallhex.surface.CrawlStats;
import wallhex.surface.CrawlStatsFile;

public final class Compare {

  private static final String DEFAULT_REQUESTS_FILE = "evaluation/results/wallhex-requests.json";
  private static final String DEFAULT_HAR_FILE = "evaluation/zap/client-spider.har";
  private static final String DEFAULT_REPORT_FILE = "evaluation/results/comparison.txt";

  private static final String CURVE_FILE_NAME = "endpoints-over-time.csv";

  private Compare() {}

  public static void main(String[] args) {
    Path requestsFile = Path.of(args.length > 0 ? args[0] : DEFAULT_REQUESTS_FILE);
    Path harFile = Path.of(args.length > 1 ? args[1] : DEFAULT_HAR_FILE);
    Path reportFile = Path.of(args.length > 2 ? args[2] : DEFAULT_REPORT_FILE);

    AttackSurface wallhex = AttackSurface.fromRequestsFile(requestsFile);
    AttackSurface zap = AttackSurface.fromHar(harFile);
    SurfaceComparison comparison = SurfaceComparison.of(wallhex, zap);

    EndpointTimeline wallhexTimeline = EndpointTimeline.of(wallhex);
    EndpointTimeline zapTimeline = EndpointTimeline.of(zap);
    String budgets = EndpointTimeline.budgetTable("wallhex", wallhexTimeline, "zap", zapTimeline);
    Path curveFile = reportFile.resolveSibling(CURVE_FILE_NAME);

    String crawlSection = crawlSection(requestsFile, harFile);

    System.out.println(comparison.summary("wallhex", "zap"));
    System.out.println(budgets);
    System.out.println(crawlSection);
    writeReport(
        reportFile, budgets + "\n" + crawlSection + "\n" + comparison.report("wallhex", "zap"));
    writeReport(
        curveFile, EndpointTimeline.curveCsv("wallhex", wallhexTimeline, "zap", zapTimeline));
    System.out.println("Report saved to " + reportFile);
    System.out.println("Curve saved to " + curveFile);
  }

  private static String crawlSection(Path requestsFile, Path harFile) {
    Path statsFile = CrawlStatsFile.siblingOf(requestsFile);
    if (!Files.exists(statsFile)) {
      return CrawlReport.SKIPPED_LINE + "\n";
    }
    try {
      CrawlStats stats = CrawlStatsFile.read(statsFile);
      Optional<Duration> zapDuration = CrawlReport.durationOf(HarReader.read(harFile));
      return CrawlReport.section(stats, zapDuration);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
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
