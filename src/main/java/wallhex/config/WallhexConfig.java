package wallhex.config;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import wallhex.auth.AuthConfig;
import wallhex.crawler.config.BrowserConfig;
import wallhex.crawler.config.CrawlingConfig;
import wallhex.engine.config.EngineConfig;

public record WallhexConfig(
    String targetUrl,
    Set<Stage> stages,
    CrawlingConfig crawling,
    BrowserConfig browser,
    Path requestsFile,
    boolean archivePrevious,
    EngineConfig engine,
    Optional<AuthConfig> auth) {

  public WallhexConfig {
    Objects.requireNonNull(targetUrl, "targetUrl");
    Objects.requireNonNull(stages, "stages");
    Objects.requireNonNull(crawling, "crawling");
    Objects.requireNonNull(browser, "browser");
    Objects.requireNonNull(requestsFile, "requestsFile");
    Objects.requireNonNull(engine, "engine");
    Objects.requireNonNull(auth, "auth");
    if (stages.isEmpty()) {
      throw new IllegalArgumentException("stages must not be empty");
    }
    stages = Set.copyOf(stages);
    boolean crawls = stages.contains(Stage.CRAWL);
    if (!crawls && engine.requestsFile() == null) {
      throw new IllegalArgumentException(
          "engine.requestsFile is required when stages does not contain crawl");
    }
    if (crawls && engine.requestsFile() != null) {
      throw new IllegalArgumentException(
          "engine.requestsFile cannot be used when stages contains crawl");
    }
  }

  public boolean runs(Stage stage) {
    return stages.contains(stage);
  }
}
