package wallhex.engine.finding;

import static org.assertj.core.api.Assertions.assertThat;
import static wallhex.engine.finding.FindingFixtures.endpoint;
import static wallhex.engine.finding.FindingFixtures.exchange;
import static wallhex.engine.finding.FindingFixtures.finding;
import static wallhex.engine.finding.FindingFixtures.host;
import static wallhex.engine.finding.FindingFixtures.parameter;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.engine.http.Exchange;

public class FindingCollectorTest {

  private final FindingCollector collector = new FindingCollector();

  @Nested
  class Report {

    @Test
    void shouldCollapseSameTypeAndLocation() {
      collector.report(finding(VulnType.SQL_INJECTION, parameter("/search", "q"), 0.9));
      collector.report(finding(VulnType.SQL_INJECTION, parameter("/search", "q"), 0.9));

      assertThat(collector.findings()).hasSize(1);
    }

    @Test
    void shouldKeepDifferentLocationsApart() {
      collector.report(finding(VulnType.SQL_INJECTION, parameter("/search", "q"), 0.9));
      collector.report(finding(VulnType.SQL_INJECTION, parameter("/search", "page"), 0.9));

      assertThat(collector.findings()).hasSize(2);
    }

    @Test
    void shouldKeepDifferentTypesApart() {
      collector.report(finding(VulnType.SQL_INJECTION, parameter("/search", "q"), 0.9));
      collector.report(finding(VulnType.REFLECTED_XSS, parameter("/search", "q"), 0.9));

      assertThat(collector.findings()).hasSize(2);
    }

    @Test
    void shouldKeepHigherConfidence() {
      collector.report(finding(VulnType.SQL_INJECTION, parameter("/search", "q"), 0.4));
      collector.report(finding(VulnType.SQL_INJECTION, parameter("/search", "q"), 0.9));
      collector.report(finding(VulnType.SQL_INJECTION, parameter("/search", "q"), 0.6));

      assertThat(collector.findings())
          .singleElement()
          .extracting(Finding::confidence)
          .isEqualTo(0.9);
    }

    @Test
    void shouldKeepFirstOnEqualConfidence() {
      Finding first =
          new Finding(
              VulnType.MISSING_HSTS, host("app.test"), exchange("https://app.test/a"), "", 1.0);
      collector.report(first);
      collector.report(
          new Finding(
              VulnType.MISSING_HSTS, host("app.test"), exchange("https://app.test/b"), "", 1.0));

      assertThat(collector.findings()).containsExactly(first);
    }

    @Test
    void shouldReportMissingHstsOnceForManyRequestsOfOneHost() {
      for (int i = 0; i < 50; i++) {
        Exchange exchange = exchange("https://app.test/page/" + i);
        collector.report(
            new Finding(
                VulnType.MISSING_HSTS,
                host(exchange.request().uri().getHost()),
                exchange,
                "no Strict-Transport-Security header",
                1.0));
      }

      assertThat(collector.findings()).hasSize(1);
    }

    @Test
    void shouldLoseNothingUnderManyThreads() throws InterruptedException {
      int threads = 16;
      int perThread = 500;
      CountDownLatch start = new CountDownLatch(1);
      CountDownLatch done = new CountDownLatch(threads);
      ExecutorService pool = Executors.newFixedThreadPool(threads);
      try {
        for (int t = 0; t < threads; t++) {
          pool.submit(
              () -> {
                try {
                  start.await();
                  for (int i = 0; i < perThread; i++) {
                    collector.report(
                        finding(VulnType.REFLECTED_XSS, parameter("/p", "q" + i), 0.5));
                    collector.report(finding(VulnType.MISSING_HSTS, host("app.test"), 1.0));
                  }
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                } finally {
                  done.countDown();
                }
              });
        }
        start.countDown();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
      } finally {
        pool.shutdownNow();
      }

      assertThat(collector.findings()).hasSize(perThread + 1);
    }
  }

  @Nested
  class Findings {

    @Test
    void shouldSortBySeverityThenTypeThenLocation() {
      collector.report(finding(VulnType.MISSING_HSTS, host("b.test"), 1.0));
      collector.report(finding(VulnType.MISSING_HSTS, host("a.test"), 1.0));
      collector.report(finding(VulnType.CORS_MISCONFIGURATION, endpoint("GET", "/api"), 1.0));
      collector.report(finding(VulnType.SQL_INJECTION, parameter("/search", "q"), 1.0));

      assertThat(collector.findings())
          .extracting(Finding::location)
          .containsExactly(
              parameter("/search", "q"), endpoint("GET", "/api"), host("a.test"), host("b.test"));
    }
  }
}
