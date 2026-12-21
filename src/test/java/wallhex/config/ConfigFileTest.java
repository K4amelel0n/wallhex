package wallhex.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.auth.Account;
import wallhex.auth.AuthConfig;
import wallhex.crawler.config.BrowserConfig;
import wallhex.crawler.config.CrawlingConfig;
import wallhex.engine.config.EngineConfig;
import wallhex.report.ReportFormat;

class ConfigFileTest {

  @TempDir Path dir;

  private Path write(String yaml) throws IOException {
    Path file = dir.resolve("config.yaml");
    Files.writeString(file, yaml);
    return file;
  }

  @Nested
  class Load {

    @Test
    void shouldReadEveryField() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test:8080
              crawling:
                maxDepth: 3
                maxStates: 50
                maxDuration: PT2M
                allowedHosts: [app.test, api.app.test]
                excludedKeywords: [logout]
              browser:
                clickableSelectors: [button]
                clickTimeout: PT3S
                networkWaitCap: PT0.5S
                overlayDismissSelectors: [".banner .close"]
              output:
                requestsFile: out/requests.json
                archivePrevious: false
              """);

      WallhexConfig config = ConfigFile.load(file);

      assertThat(config.targetUrl()).isEqualTo("http://app.test:8080");
      assertThat(config.crawling())
          .isEqualTo(
              new CrawlingConfig(
                  3,
                  50,
                  Duration.ofMinutes(2),
                  Set.of("app.test", "api.app.test"),
                  List.of("logout")));
      assertThat(config.browser())
          .isEqualTo(
              new BrowserConfig(
                  List.of("button"),
                  Duration.ofSeconds(3),
                  Duration.ofMillis(500),
                  Set.of("app.test", "api.app.test"),
                  List.of(".banner .close")));
      assertThat(config.requestsFile()).isEqualTo(Path.of("out/requests.json"));
      assertThat(config.archivePrevious()).isFalse();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(booleans = {true, false})
    void shouldReadArchivePrevious(boolean archivePrevious) throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              output:
                archivePrevious: %s
              """
                  .formatted(archivePrevious));

      assertThat(ConfigFile.load(file).archivePrevious()).isEqualTo(archivePrevious);
    }

    @Test
    void shouldReadReportFormats() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              output:
                reports: [json, markdown, html]
              """);

      assertThat(ConfigFile.load(file).reportFormats())
          .containsExactlyInAnyOrder(ReportFormat.JSON, ReportFormat.MARKDOWN, ReportFormat.HTML);
    }

    @Test
    void shouldWriteJsonReportByDefault() throws IOException {
      Path file = write("target:\n  url: http://app.test\n");

      assertThat(ConfigFile.load(file).reportFormats()).containsExactly(ReportFormat.JSON);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"[pdf]", "[]"})
    void shouldRejectInvalidReportFormats(String reports) throws IOException {
      Path file = write("target:\n  url: http://app.test\noutput:\n  reports: " + reports + "\n");

      assertThatThrownBy(() -> ConfigFile.load(file)).isInstanceOf(ConfigException.class);
    }

    @Test
    void shouldFallBackToDefaultsForMissingFields() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              crawling:
                maxDepth: 2
              """);

      WallhexConfig config = ConfigFile.load(file);

      CrawlingConfig crawlingDefaults = CrawlingConfig.forRoot("http://app.test");
      assertThat(config.crawling().maxDepth()).isEqualTo(2);
      assertThat(config.crawling().maxStates()).isEqualTo(crawlingDefaults.maxStates());
      assertThat(config.crawling().maxDuration()).isEqualTo(crawlingDefaults.maxDuration());
      assertThat(config.crawling().excludedKeywords())
          .isEqualTo(crawlingDefaults.excludedKeywords());
      assertThat(config.browser())
          .isEqualTo(BrowserConfig.defaults().withWaitHosts(Set.of("app.test")));
      assertThat(config.requestsFile()).isEqualTo(ConfigFile.DEFAULT_REQUESTS_FILE);
      assertThat(config.archivePrevious()).isTrue();
    }

    @Test
    void shouldDeriveAllowedHostsFromTargetUrl() throws IOException {
      Path file = write("target:\n  url: http://App.Test:3001/#/\n");

      WallhexConfig config = ConfigFile.load(file);

      assertThat(config.crawling().allowedHosts()).containsExactly("app.test");
    }

    @Test
    void shouldWaitForAllowedHosts() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              crawling:
                allowedHosts: [app.test, cdn.test]
              """);

      WallhexConfig config = ConfigFile.load(file);

      assertThat(config.browser().waitHosts()).containsExactlyInAnyOrder("app.test", "cdn.test");
    }

    @Test
    void shouldUseDefaultOverlayDismissSelectorsWhenMissing() throws IOException {
      Path file = write("target:\n  url: http://app.test\n");

      WallhexConfig config = ConfigFile.load(file);

      assertThat(config.browser().overlayDismissSelectors())
          .isEqualTo(BrowserConfig.defaults().overlayDismissSelectors());
    }

    @Test
    void shouldAcceptEmptyOverlayDismissSelectors() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              browser:
                overlayDismissSelectors: []
              """);

      WallhexConfig config = ConfigFile.load(file);

      assertThat(config.browser().overlayDismissSelectors()).isEmpty();
    }
  }

  @Nested
  class Engine {

    @Test
    void shouldReadEveryField() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              stages: [test]
              engine:
                requestsFile: in/requests.json
                findingsFile: out/findings.json
                excludedPathKeywords: [logout, reset]
                excludedMethods: [DELETE, PUT]
              """);

      EngineConfig engine = ConfigFile.load(file).engine();

      assertThat(engine)
          .isEqualTo(
              new EngineConfig(
                  Path.of("in/requests.json"),
                  Path.of("out/findings.json"),
                  List.of("logout", "reset"),
                  Set.of("DELETE", "PUT")));
    }

    @Test
    void shouldFallBackToDefaultsWhenSectionIsMissing() throws IOException {
      Path file = write("target:\n  url: http://app.test\n");

      EngineConfig engine = ConfigFile.load(file).engine();

      assertThat(engine).isEqualTo(EngineConfig.defaults());
    }

    @Test
    void shouldCrawlWhenRequestsFileIsMissing() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              engine:
                findingsFile: out/findings.json
              """);

      EngineConfig engine = ConfigFile.load(file).engine();

      assertThat(engine.requestsFile()).isNull();
      assertThat(engine.findingsFile()).isEqualTo(Path.of("out/findings.json"));
    }

    @Test
    void shouldAcceptEmptyExclusions() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              engine:
                excludedPathKeywords: []
                excludedMethods: []
              """);

      EngineConfig engine = ConfigFile.load(file).engine();

      assertThat(engine.excludedPathKeywords()).isEmpty();
      assertThat(engine.excludedMethods()).isEmpty();
    }

    @Test
    void shouldKeepOutputRequestsFileSeparateFromEngineInput() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              stages: [test]
              output:
                requestsFile: out/crawled.json
              engine:
                requestsFile: in/saved.json
              """);

      WallhexConfig config = ConfigFile.load(file);

      assertThat(config.requestsFile()).isEqualTo(Path.of("out/crawled.json"));
      assertThat(config.engine().requestsFile()).isEqualTo(Path.of("in/saved.json"));
    }

    @Test
    void shouldRejectBlankExcludedMethod() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              engine:
                excludedMethods: [" "]
              """);

      assertThatThrownBy(() -> ConfigFile.load(file))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("excludedMethods must not contain blank entries");
    }

    @Test
    void shouldRejectUnknownKey() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              engine:
                requestBudget: 100
              """);

      assertThatThrownBy(() -> ConfigFile.load(file))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("requestBudget");
    }
  }

  @Nested
  class Auth {

    @Test
    void shouldReadEveryField() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://localhost:3001
              auth:
                loginUrl: http://localhost:3001/#/login
                loggedInIndicator: "#logout"
                usernameSelector: "#email"
                passwordSelector: "#password"
                submitSelector: "#loginButton"
                crawlAs: bob
                accounts:
                  - id: alice
                    username: jim@juice-sh.op
                    password: ncc-1701
                  - id: bob
                    username: bender@juice-sh.op
                    password: OhG0dPlease1nsertLiquor!
              """);

      AuthConfig auth = ConfigFile.load(file).auth().orElseThrow();

      assertThat(auth)
          .isEqualTo(
              new AuthConfig(
                  "http://localhost:3001/#/login",
                  "#logout",
                  "#email",
                  "#password",
                  "#loginButton",
                  "bob",
                  List.of(
                      new Account("alice", "jim@juice-sh.op", "ncc-1701"),
                      new Account("bob", "bender@juice-sh.op", "OhG0dPlease1nsertLiquor!"))));
      assertThat(auth.crawlAccount().id()).isEqualTo("bob");
    }

    @Test
    void shouldCrawlAnonymouslyWhenSectionIsMissing() throws IOException {
      Path file = write("target:\n  url: http://app.test\n");

      assertThat(ConfigFile.load(file).auth()).isEmpty();
    }

    @Test
    void shouldUseDefaultSelectors() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              auth:
                loginUrl: http://app.test/login
                loggedInIndicator: "#logout"
                crawlAs: alice
                accounts:
                  - {id: alice, username: alice, password: secret}
              """);

      AuthConfig auth = ConfigFile.load(file).auth().orElseThrow();

      assertThat(auth.usernameSelector()).isEqualTo(AuthConfig.DEFAULT_USERNAME_SELECTOR);
      assertThat(auth.passwordSelector()).isEqualTo(AuthConfig.DEFAULT_PASSWORD_SELECTOR);
      assertThat(auth.submitSelector()).isEqualTo(AuthConfig.DEFAULT_SUBMIT_SELECTOR);
    }

    @Test
    void shouldRejectUnknownCrawlAs() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              auth:
                loginUrl: http://app.test/login
                loggedInIndicator: "#logout"
                crawlAs: carol
                accounts:
                  - {id: alice, username: alice, password: secret}
              """);

      assertThatThrownBy(() -> ConfigFile.load(file))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("crawlAs names no account: carol");
    }

    @Test
    void shouldRejectMissingAccounts() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              auth:
                loginUrl: http://app.test/login
                loggedInIndicator: "#logout"
                crawlAs: alice
              """);

      assertThatThrownBy(() -> ConfigFile.load(file))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("accounts must not be empty");
    }

    @Test
    void shouldRejectUnknownKey() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              auth:
                loginUrl: http://app.test/login
                logoutUrl: http://app.test/logout
              """);

      assertThatThrownBy(() -> ConfigFile.load(file))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("logoutUrl");
    }
  }

  @Nested
  class Stages {

    private WallhexConfig load(String stagesAndEngine) throws IOException {
      return ConfigFile.load(write("target:\n  url: http://app.test\n" + stagesAndEngine));
    }

    @Test
    void shouldRunCrawlAndTestByDefault() throws IOException {
      WallhexConfig config = load("");

      assertThat(config.stages()).containsExactlyInAnyOrder(Stage.CRAWL, Stage.TEST);
      assertThat(config.runs(Stage.CRAWL)).isTrue();
      assertThat(config.runs(Stage.TEST)).isTrue();
    }

    @Test
    void shouldRunOnlyCrawl() throws IOException {
      WallhexConfig config = load("stages: [crawl]\n");

      assertThat(config.runs(Stage.CRAWL)).isTrue();
      assertThat(config.runs(Stage.TEST)).isFalse();
    }

    @Test
    void shouldRunOnlyTestFromRequestsFile() throws IOException {
      WallhexConfig config = load("stages: [test]\nengine:\n  requestsFile: in/requests.json\n");

      assertThat(config.runs(Stage.CRAWL)).isFalse();
      assertThat(config.runs(Stage.TEST)).isTrue();
      assertThat(config.engine().requestsFile()).isEqualTo(Path.of("in/requests.json"));
    }

    @Test
    void shouldIgnoreCaseAndDuplicates() throws IOException {
      WallhexConfig config = load("stages: [Crawl, CRAWL, test]\n");

      assertThat(config.stages()).containsExactlyInAnyOrder(Stage.CRAWL, Stage.TEST);
    }

    @Test
    void shouldRejectUnknownStage() throws IOException {
      assertThatThrownBy(() -> load("stages: [scan]\n"))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("unknown stage 'scan'")
          .hasMessageContaining("crawl, test");
    }

    @Test
    void shouldRejectEmptyStages() {
      assertThatThrownBy(() -> load("stages: []\n"))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("stages must not be empty");
    }

    @Test
    void shouldRequireRequestsFileForTestOnly() {
      assertThatThrownBy(() -> load("stages: [test]\n"))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("engine.requestsFile is required");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"[crawl]", "[crawl, test]"})
    void shouldRejectRequestsFileWhenCrawling(String stages) {
      assertThatThrownBy(() -> load("stages: " + stages + "\nengine:\n  requestsFile: in.json\n"))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("engine.requestsFile cannot be used");
    }
  }

  @Nested
  class TargetFiles {

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"juice-shop", "dvwa"})
    void shouldLoadAndWriteToTargetResultsDir(String target) {
      WallhexConfig config = ConfigFile.load(Path.of("evaluation/targets", target + ".yaml"));

      assertThat(config.requestsFile())
          .isEqualTo(Path.of("evaluation/results", target, "wallhex-requests.json"));
      assertThat(config.engine().findingsFile())
          .isEqualTo(Path.of("evaluation/results", target, "findings.json"));
      assertThat(config.engine().requestsFile()).isNull();
      assertThat(config.stages()).containsExactlyInAnyOrder(Stage.CRAWL, Stage.TEST);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"juice-shop", "dvwa"})
    void shouldCrawlOnlyInCrawlFile(String target) {
      WallhexConfig config = ConfigFile.load(Path.of("evaluation/targets", target + "-crawl.yaml"));

      assertThat(config.stages()).containsExactly(Stage.CRAWL);
      assertThat(config.requestsFile())
          .isEqualTo(Path.of("evaluation/results", target, "wallhex-requests.json"));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"juice-shop", "dvwa"})
    void shouldTestOnlyFromCrawledRequestsInTestFile(String target) {
      WallhexConfig config = ConfigFile.load(Path.of("evaluation/targets", target + "-test.yaml"));

      assertThat(config.stages()).containsExactly(Stage.TEST);
      assertThat(config.engine().requestsFile())
          .isEqualTo(Path.of("evaluation/results", target, "wallhex-requests.json"));
      assertThat(config.engine().findingsFile())
          .isEqualTo(Path.of("evaluation/results", target, "findings.json"));
    }

    @Test
    void shouldNotCarryJuiceShopSelectorsForDvwa() {
      WallhexConfig config = ConfigFile.load(Path.of("evaluation/targets/dvwa.yaml"));

      assertThat(config.browser().overlayDismissSelectors()).isEmpty();
    }
  }

  @Nested
  class Errors {

    @Test
    void shouldReportMissingFile() {
      Path file = dir.resolve("missing.yaml");

      assertThatThrownBy(() -> ConfigFile.load(file))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("Config file not found")
          .hasMessageContaining("missing.yaml");
    }

    @Test
    void shouldRejectUnknownKey() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              crawling:
                maxDeph: 3
              """);

      assertThatThrownBy(() -> ConfigFile.load(file))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("maxDeph");
    }

    @Test
    void shouldRejectMalformedValue() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              crawling:
                maxDuration: ten minutes
              """);

      assertThatThrownBy(() -> ConfigFile.load(file))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("maxDuration");
    }

    @Test
    void shouldRejectInvalidValue() throws IOException {
      Path file =
          write(
              """
              target:
                url: http://app.test
              crawling:
                maxDepth: -1
              """);

      assertThatThrownBy(() -> ConfigFile.load(file))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("maxDepth must not be negative");
    }

    @ParameterizedTest(name = "yaml=\"{0}\"")
    @ValueSource(strings = {"---\n", "crawling:\n  maxDepth: 3\n", "target:\n  url: \"\"\n"})
    void shouldRejectMissingTargetUrl(String yaml) throws IOException {
      Path file = write(yaml);

      assertThatThrownBy(() -> ConfigFile.load(file))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("target.url is required");
    }

    @Test
    void shouldRejectTargetUrlWithoutHost() throws IOException {
      Path file = write("target:\n  url: not-a-url\n");

      assertThatThrownBy(() -> ConfigFile.load(file))
          .isInstanceOf(ConfigException.class)
          .hasMessageContaining("rootUrl has no host");
    }
  }
}
