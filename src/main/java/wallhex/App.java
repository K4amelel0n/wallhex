package wallhex;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import wallhex.crawler.browser.PlaywrightBrowser;
import wallhex.crawler.engine.CrawlerEngine;
import wallhex.crawler.model.BrowserConfig;
import wallhex.crawler.model.CrawlResult;
import wallhex.crawler.model.CrawlingConfig;
import wallhex.crawler.policy.CrawlingPolicy;
import wallhex.crawler.worker.CrawlerWorker;

public class App {

  private static final Logger log = LoggerFactory.getLogger(App.class);

  private static final String DEFAULT_ROOT_URL = "http://localhost:3000";

  public static void main(String[] args) {
    String rootUrl = args.length > 0 ? args[0] : DEFAULT_ROOT_URL;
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
  }
}
