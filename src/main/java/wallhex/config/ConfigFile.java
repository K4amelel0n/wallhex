package wallhex.config;

import static java.util.Objects.requireNonNullElse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.dataformat.yaml.YAMLMapper;
import wallhex.crawler.model.BrowserConfig;
import wallhex.crawler.model.CrawlingConfig;

/**
 * Reads the YAML config file. The records below mirror the file; every field is nullable, so a key
 * left out of the file is {@code null} and falls back to the default.
 */
public final class ConfigFile {

  public static final Path DEFAULT_REQUESTS_FILE = Path.of("wallhex-requests.json");

  private static final YAMLMapper MAPPER =
      YAMLMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

  record FileContent(Target target, Crawling crawling, Browser browser, Output output) {}

  record Target(String url) {}

  record Crawling(
      Integer maxDepth,
      Integer maxStates,
      Duration maxDuration,
      Set<String> allowedHosts,
      List<String> excludedKeywords) {}

  record Browser(
      List<String> clickableSelectors,
      Duration clickTimeout,
      Duration networkWaitCap,
      List<String> overlayDismissSelectors) {}

  record Output(Path requestsFile) {}

  private ConfigFile() {}

  public static WallhexConfig load(Path file) {
    FileContent content = read(file);
    try {
      return toConfig(content);
    } catch (IllegalArgumentException e) {
      throw new ConfigException("Invalid config file " + file + ": " + e.getMessage(), e);
    }
  }

  private static FileContent read(Path file) {
    try {
      FileContent content = MAPPER.readValue(Files.readString(file), FileContent.class);
      // A YAML document with no content (e.g. only "---") is read as null.
      return requireNonNullElse(content, new FileContent(null, null, null, null));
    } catch (NoSuchFileException e) {
      throw new ConfigException("Config file not found: " + file, e);
    } catch (IOException e) {
      throw new ConfigException("Cannot read config file " + file + ": " + e.getMessage(), e);
    } catch (JacksonException e) {
      throw new ConfigException(
          "Invalid config file " + file + " at " + keyOf(e) + ": " + e.getOriginalMessage(), e);
    }
  }

  /** The YAML key where Jackson failed, e.g. {@code crawling.maxDepth}. */
  private static String keyOf(JacksonException e) {
    List<String> parts = new ArrayList<>();
    for (JacksonException.Reference ref : e.getPath()) {
      parts.add(ref.getPropertyName() != null ? ref.getPropertyName() : "[" + ref.getIndex() + "]");
    }
    return parts.isEmpty() ? "top level" : String.join(".", parts);
  }

  private static WallhexConfig toConfig(FileContent content) {
    Target target = requireNonNullElse(content.target(), new Target(null));
    if (target.url() == null || target.url().isBlank()) {
      throw new IllegalArgumentException("target.url is required");
    }
    String url = target.url();

    Crawling crawling =
        requireNonNullElse(content.crawling(), new Crawling(null, null, null, null, null));
    CrawlingConfig crawlingConfig =
        new CrawlingConfig(
            requireNonNullElse(crawling.maxDepth(), CrawlingConfig.DEFAULT_MAX_DEPTH),
            requireNonNullElse(crawling.maxStates(), CrawlingConfig.DEFAULT_MAX_STATES),
            requireNonNullElse(crawling.maxDuration(), CrawlingConfig.DEFAULT_MAX_DURATION),
            requireNonNullElse(crawling.allowedHosts(), Set.of(CrawlingConfig.hostOf(url))),
            requireNonNullElse(
                crawling.excludedKeywords(), CrawlingConfig.DEFAULT_EXCLUDED_KEYWORDS));

    Browser browser = requireNonNullElse(content.browser(), new Browser(null, null, null, null));
    BrowserConfig defaults = BrowserConfig.defaults();
    BrowserConfig browserConfig =
        new BrowserConfig(
            requireNonNullElse(browser.clickableSelectors(), defaults.clickableSelectors()),
            requireNonNullElse(browser.clickTimeout(), defaults.clickTimeout()),
            requireNonNullElse(browser.networkWaitCap(), defaults.networkWaitCap()),
            crawlingConfig.allowedHosts(),
            requireNonNullElse(
                browser.overlayDismissSelectors(), defaults.overlayDismissSelectors()));

    Output output = requireNonNullElse(content.output(), new Output(null));
    Path requestsFile = requireNonNullElse(output.requestsFile(), DEFAULT_REQUESTS_FILE);

    return new WallhexConfig(url, crawlingConfig, browserConfig, requestsFile);
  }
}
