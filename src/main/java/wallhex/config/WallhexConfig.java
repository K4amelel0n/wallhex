package wallhex.config;

import java.nio.file.Path;
import java.util.Objects;
import wallhex.crawler.model.BrowserConfig;
import wallhex.crawler.model.CrawlingConfig;

/** Everything one run needs, built from the config file and the defaults. */
public record WallhexConfig(
    String targetUrl, CrawlingConfig crawling, BrowserConfig browser, Path requestsFile) {

  public WallhexConfig {
    Objects.requireNonNull(targetUrl, "targetUrl");
    Objects.requireNonNull(crawling, "crawling");
    Objects.requireNonNull(browser, "browser");
    Objects.requireNonNull(requestsFile, "requestsFile");
  }
}
