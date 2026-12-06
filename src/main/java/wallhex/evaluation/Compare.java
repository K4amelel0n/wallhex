package wallhex.evaluation;

import java.nio.file.Path;

public final class Compare {

  private static final String DEFAULT_REQUESTS_FILE = "evaluation/results/wallhex-requests.json";
  private static final String DEFAULT_HAR_FILE = "evaluation/zap/ajax-spider.har";

  private Compare() {}

  public static void main(String[] args) {
    Path requestsFile = Path.of(args.length > 0 ? args[0] : DEFAULT_REQUESTS_FILE);
    Path harFile = Path.of(args.length > 1 ? args[1] : DEFAULT_HAR_FILE);

    AttackSurface wallhex = AttackSurface.fromRequestsFile(requestsFile);
    AttackSurface zap = AttackSurface.fromHar(harFile);

    System.out.println(SurfaceComparison.of(wallhex, zap).summary("wallhex", "zap"));
  }
}
