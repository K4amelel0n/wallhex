package wallhex;

import java.io.IOException;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.List;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import wallhex.config.ConfigException;
import wallhex.config.ConfigFile;
import wallhex.config.Stage;
import wallhex.config.WallhexConfig;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.engine.CrawlerEngine;
import wallhex.crawler.result.CrawlResult;
import wallhex.crawler.scheduling.CrawlingPolicy;
import wallhex.crawler.worker.CrawlerWorker;
import wallhex.engine.TestEngine;
import wallhex.engine.config.EngineConfig;
import wallhex.engine.finding.Finding;
import wallhex.engine.finding.FindingsFile;
import wallhex.engine.finding.Reporter;
import wallhex.engine.http.Http;
import wallhex.engine.model.RequestExclusions;
import wallhex.engine.rule.Rule;
import wallhex.engine.rule.RuleRegistry;
import wallhex.engine.rules.MissingSecurityHeaders;
import wallhex.engine.rules.SqlInjection;
import wallhex.engine.rules.cookies.CookieWithoutHttpOnly;
import wallhex.engine.rules.cookies.CookieWithoutSameSite;
import wallhex.engine.rules.cookies.CookieWithoutSecure;
import wallhex.surface.CrawlStatsFile;
import wallhex.surface.FilteredRequests;
import wallhex.surface.OutputArchive;
import wallhex.surface.RequestsFile;

public class App {

  private static final Logger log = LoggerFactory.getLogger(App.class);

  private static final String USAGE = "Usage: wallhex --config <file.yaml>";
  private static final long NO_REQUEST_LIMIT = Long.MAX_VALUE;
  private static final OutputArchive ARCHIVE = new OutputArchive(ZoneId.systemDefault());
  private static final List<Rule> RULES = List.of(new MissingSecurityHeaders(), new SqlInjection(), new CookieWithoutSecure(), new CookieWithoutHttpOnly(), new CookieWithoutSameSite());

  static void main(String[] args) {
    if (args.length != 2 || !args[0].equals("--config")) {
      System.err.println(USAGE);
      System.exit(2);
      return;
    }

    WallhexConfig config;
    try {
      config = ConfigFile.load(Path.of(args[1]));
    } catch (ConfigException e) {
      log.error(e.getMessage());
      System.exit(1);
      return;
    }

    try {
      List<CapturedRequest> requests =
          config.runs(Stage.CRAWL) ? crawl(config) : readRequests(config.engine());
      if (config.runs(Stage.TEST)) {
        runTests(config.engine(), config.archivePrevious(), requests);
      }
    } catch (IOException | JacksonException e) {
      log.error("Wallhex failed: {}", e.getMessage());
      System.exit(1);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      log.error("Wallhex interrupted");
      System.exit(1);
    }
  }

  private static List<CapturedRequest> readRequests(EngineConfig config) throws IOException {
    log.info("Reading requests from {}", config.requestsFile());
    return RequestsFile.read(config.requestsFile());
  }

  private static List<CapturedRequest> crawl(WallhexConfig config) throws IOException {
    String rootUrl = config.targetUrl();
    Path requestsFile = config.requestsFile();
    log.info("Crawling {}", rootUrl);

    CrawlingPolicy policy = new CrawlingPolicy(config.crawling());
    CrawlerEngine engine =
        new CrawlerEngine(
            new CrawlerWorker(new PlaywrightBrowser(config.browser())), policy, rootUrl);

    CrawlResult result = engine.crawl();

    log.info("Pages: {}", result.graph().pageCount());
    log.info("Components: {}", result.graph().componentCount());
    log.info("Requests captured by clicks: {}", result.requests().size());
    log.info("Requests captured on first page loads: {}", result.pageRequests().size());
    log.info(
        "Tasks executed={}, failed={}, reloadsAvoided={}",
        result.counters().executedTasks(),
        result.counters().failedTasks(),
        result.counters().reloadsAvoided());
    log.info("Failures by kind: {}", new TreeMap<>(result.counters().failuresByKind()));
    log.info(
        "Found but not visited: pendingAtEnd={}, skippedByPolicy={}",
        result.counters().pendingAtEnd(),
        result.counters().skippedByPolicy());
    log.info("Skipped by reason: {}", new TreeMap<>(result.counters().skippedByReason()));

    log.info("Forms captured: {}", result.forms().size());
    log.info("Forms captured on page loads: {}", result.pageForms().size());

    Path statsFile = CrawlStatsFile.siblingOf(requestsFile);
    archivePrevious(config.archivePrevious(), requestsFile, statsFile);

    RequestsFile.write(result, requestsFile);
    log.info("Requests saved to {}", requestsFile);

    CrawlStatsFile.write(result, statsFile);
    log.info("Crawl stats saved to {}", statsFile);
    return RequestsFile.requestsOf(result);
  }

  private static void runTests(
      EngineConfig config, boolean archivePrevious, List<CapturedRequest> requests)
      throws IOException, InterruptedException {
    List<CapturedRequest> testable = FilteredRequests.from(requests).testable();
    log.info("Testing {} of {} requests", testable.size(), requests.size());

    Reporter reporter = new Reporter();
    RequestExclusions exclusions =
        new RequestExclusions(config.excludedPathKeywords(), config.excludedMethods());
    int failedTasks;
    try (Http http = new Http(NO_REQUEST_LIMIT)) {
      RuleRegistry registry = new RuleRegistry(RULES, http, reporter);
      failedTasks = new TestEngine(registry, exclusions, http).run(testable);
    }

    List<Finding> findings = reporter.findings();
    archivePrevious(archivePrevious, config.findingsFile());
    FindingsFile.write(findings, config.findingsFile());
    log.info("Findings: {}, failed tasks: {}", findings.size(), failedTasks);
    log.info("Findings saved to {}", config.findingsFile());
  }

  private static void archivePrevious(boolean enabled, Path... files) throws IOException {
    if (!enabled) {
      return;
    }
    for (Path file : files) {
      ARCHIVE.archive(file).ifPresent(archived -> log.info("Archived {} to {}", file, archived));
    }
  }
}
