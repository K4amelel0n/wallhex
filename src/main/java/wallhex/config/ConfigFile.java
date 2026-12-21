package wallhex.config;

import static java.util.Objects.requireNonNullElse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.dataformat.yaml.YAMLMapper;
import wallhex.auth.Account;
import wallhex.auth.AuthConfig;
import wallhex.crawler.config.BrowserConfig;
import wallhex.crawler.config.CrawlingConfig;
import wallhex.engine.config.EngineConfig;
import wallhex.report.ReportFormat;

public final class ConfigFile {

  public static final Path DEFAULT_REQUESTS_FILE = Path.of("wallhex-requests.json");
  public static final boolean DEFAULT_ARCHIVE_PREVIOUS = true;
  public static final Set<ReportFormat> DEFAULT_REPORT_FORMATS = Set.of(ReportFormat.JSON);

  private static final YAMLMapper MAPPER =
      YAMLMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

  record FileContent(
      Target target,
      List<String> stages,
      Crawling crawling,
      Browser browser,
      Output output,
      Engine engine,
      Auth auth) {}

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

  record Output(Path requestsFile, Boolean archivePrevious, List<String> reports) {}

  record Engine(
      Path requestsFile,
      Path findingsFile,
      List<String> excludedPathKeywords,
      Set<String> excludedMethods) {}

  record Auth(
      String loginUrl,
      String loggedInIndicator,
      String usernameSelector,
      String passwordSelector,
      String submitSelector,
      String crawlAs,
      List<AccountEntry> accounts) {}

  record AccountEntry(String id, String username, String password) {}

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
      return requireNonNullElse(content, new FileContent(null, null, null, null, null, null, null));
    } catch (NoSuchFileException e) {
      throw new ConfigException("Config file not found: " + file, e);
    } catch (IOException e) {
      throw new ConfigException("Cannot read config file " + file + ": " + e.getMessage(), e);
    } catch (JacksonException e) {
      throw new ConfigException(
          "Invalid config file " + file + " at " + keyOf(e) + ": " + e.getOriginalMessage(), e);
    }
  }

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

    Set<Stage> stages =
        content.stages() == null
            ? EnumSet.allOf(Stage.class)
            : content.stages().stream()
                .map(Stage::parse)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Stage.class)));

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

    Output output = requireNonNullElse(content.output(), new Output(null, null, null));
    Path requestsFile = requireNonNullElse(output.requestsFile(), DEFAULT_REQUESTS_FILE);
    boolean archivePrevious =
        requireNonNullElse(output.archivePrevious(), DEFAULT_ARCHIVE_PREVIOUS);
    Set<ReportFormat> reportFormats =
        output.reports() == null
            ? DEFAULT_REPORT_FORMATS
            : output.reports().stream()
                .map(ReportFormat::parse)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(ReportFormat.class)));

    Engine engine = requireNonNullElse(content.engine(), new Engine(null, null, null, null));
    EngineConfig engineConfig =
        new EngineConfig(
            engine.requestsFile(),
            requireNonNullElse(engine.findingsFile(), EngineConfig.DEFAULT_FINDINGS_FILE),
            requireNonNullElse(
                engine.excludedPathKeywords(), EngineConfig.DEFAULT_EXCLUDED_PATH_KEYWORDS),
            requireNonNullElse(engine.excludedMethods(), EngineConfig.DEFAULT_EXCLUDED_METHODS));

    return new WallhexConfig(
        url,
        stages,
        crawlingConfig,
        browserConfig,
        requestsFile,
        archivePrevious,
        reportFormats,
        engineConfig,
        Optional.ofNullable(content.auth()).map(ConfigFile::toAuthConfig));
  }

  private static AuthConfig toAuthConfig(Auth auth) {
    List<AccountEntry> entries = requireNonNullElse(auth.accounts(), List.of());
    List<Account> accounts =
        entries.stream()
            .map(entry -> new Account(entry.id(), entry.username(), entry.password()))
            .toList();
    return new AuthConfig(
        auth.loginUrl(),
        auth.loggedInIndicator(),
        requireNonNullElse(auth.usernameSelector(), AuthConfig.DEFAULT_USERNAME_SELECTOR),
        requireNonNullElse(auth.passwordSelector(), AuthConfig.DEFAULT_PASSWORD_SELECTOR),
        requireNonNullElse(auth.submitSelector(), AuthConfig.DEFAULT_SUBMIT_SELECTOR),
        auth.crawlAs(),
        accounts);
  }
}
