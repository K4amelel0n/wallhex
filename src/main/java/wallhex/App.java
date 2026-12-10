package wallhex;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import wallhex.config.ConfigException;
import wallhex.config.ConfigFile;
import wallhex.config.WallhexConfig;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.engine.CrawlerEngine;
import wallhex.crawler.result.CrawlResult;
import wallhex.crawler.scheduling.CrawlingPolicy;
import wallhex.crawler.worker.CrawlerWorker;
import wallhex.surface.RequestsFile;

public class App {

  private static final Logger log = LoggerFactory.getLogger(App.class);

  private static final String USAGE = "Usage: wallhex --config <file.yaml>";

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
    log.info(
        "Found but not visited: pendingAtEnd={}, skippedByPolicy={}",
        result.counters().pendingAtEnd(),
        result.counters().skippedByPolicy());

    log.info("Forms captured: {}", result.forms().size());
    log.info("Forms captured on page loads: {}", result.pageForms().size());

    try {
      RequestsFile.write(result, requestsFile);
      log.info("Requests saved to {}", requestsFile);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
