package wallhex;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.engine.CrawlerEngine;
import wallhex.crawler.model.BrowserConfig;
import wallhex.crawler.model.CrawlResult;
import wallhex.crawler.model.CrawlingConfig;
import wallhex.crawler.policy.CrawlingPolicy;
import wallhex.crawler.worker.CrawlerWorker;
import wallhex.evaluation.RequestsFile;

public class App {

  private static final Logger log = LoggerFactory.getLogger(App.class);

  private static final String DEFAULT_ROOT_URL = "http://localhost:3000";
  private static final String DEFAULT_REQUESTS_FILE = "evaluation/results/wallhex-requests.json";

  public static void main(String[] args) {
    String rootUrl = args.length > 0 ? args[0] : DEFAULT_ROOT_URL;
    Path requestsFile = Path.of(args.length > 1 ? args[1] : DEFAULT_REQUESTS_FILE);
    log.info("Crawling {}", rootUrl);

    CrawlingConfig crawlingConfig = CrawlingConfig.forRoot(rootUrl);
    CrawlingPolicy policy = new CrawlingPolicy(crawlingConfig);
    BrowserConfig browserConfig =
        BrowserConfig.defaults().withWaitHosts(crawlingConfig.allowedHosts());
    CrawlerEngine engine =
        new CrawlerEngine(new CrawlerWorker(new PlaywrightBrowser(browserConfig)), policy, rootUrl);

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
