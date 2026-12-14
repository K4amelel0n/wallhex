package wallhex.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

public class GroundTruthScoreTest {

  private static final String SQLI = "SQL_INJECTION";
  private static final String HTTPONLY = "COOKIE_WITHOUT_HTTPONLY";
  private static final String SECURE = "COOKIE_WITHOUT_SECURE";
  private static final String HEADERS = "MISSING_SECURITY_HEADERS";

  private static final GroundTruthEntry SQLI_ERROR =
      entry("sqli-error", "GET", "/sqli/error", "name", "QUERY", "any", SQLI, true);
  private static final GroundTruthEntry SQLI_ERROR_SAFE =
      entry("sqli-error-safe", "GET", "/sqli/error/safe", "name", "QUERY", "any", SQLI, false);
  private static final GroundTruthEntry CART_HTTPONLY =
      entry(
          "cookie-cart-id-httponly",
          "GET",
          "/cookies/cart",
          "cart_id",
          "COOKIE",
          "any",
          HTTPONLY,
          true);
  private static final GroundTruthEntry THEME_HTTPONLY =
      entry(
          "cookie-theme-httponly",
          "GET",
          "/cookies/theme",
          "theme",
          "COOKIE",
          "any",
          HTTPONLY,
          false);
  private static final GroundTruthEntry CHECKOUT_SECURE =
      entry(
          "cookie-checkout-token-secure",
          "GET",
          "/cookies/checkout",
          "checkout_token",
          "COOKIE",
          "https",
          SECURE,
          true);
  private static final GroundTruthEntry HEADERS_CONTACT =
      entry("headers-contact", "GET", "/headers/contact", null, "ENDPOINT", "any", HEADERS, true);

  private static final GroundTruth TRUTH =
      new GroundTruth(
          List.of(
              SQLI_ERROR,
              SQLI_ERROR_SAFE,
              CART_HTTPONLY,
              THEME_HTTPONLY,
              CHECKOUT_SECURE,
              HEADERS_CONTACT));

  private static final ReportedFinding SQLI_ON_ERROR =
      new ReportedFinding(SQLI, "insertion-point", null, "GET", "/sqli/error", "QUERY", "name");
  private static final ReportedFinding HTTPONLY_ON_THEME =
      new ReportedFinding(HTTPONLY, "cookie", "localhost", null, null, null, "theme");
  private static final ReportedFinding HEADERS_ON_HOST =
      new ReportedFinding(HEADERS, "host", "localhost", null, null, null, null);
  private static final ReportedFinding HEADERS_ON_CONTACT =
      new ReportedFinding(HEADERS, "endpoint", null, "GET", "/headers/contact", null, null);

  private static GroundTruthEntry entry(
      String id,
      String method,
      String path,
      String param,
      String location,
      String scheme,
      String vulnType,
      boolean vulnerable) {
    return new GroundTruthEntry(
        id, method, path, param, location, scheme, vulnType, vulnerable, null);
  }

  @Nested
  class Of {

    @ParameterizedTest(name = "{0}")
    @MethodSource("outcomeCases")
    void shouldClassifyEntry(String name, GroundTruthEntry entry, Outcome expected) {
      GroundTruthScore score =
          GroundTruthScore.of(TRUTH, List.of(SQLI_ON_ERROR, HTTPONLY_ON_THEME), "http");

      assertEquals(expected, score.outcomes().get(entry));
    }

    static Stream<Arguments> outcomeCases() {
      return Stream.of(
          Arguments.of("reported vulnerable entry is TP", SQLI_ERROR, Outcome.TRUE_POSITIVE),
          Arguments.of("unreported safe entry is TN", SQLI_ERROR_SAFE, Outcome.TRUE_NEGATIVE),
          Arguments.of("unreported vulnerable entry is FN", CART_HTTPONLY, Outcome.FALSE_NEGATIVE),
          Arguments.of("reported safe entry is FP", THEME_HTTPONLY, Outcome.FALSE_POSITIVE),
          Arguments.of("unreported endpoint entry is FN", HEADERS_CONTACT, Outcome.FALSE_NEGATIVE));
    }

    @Test
    void shouldMatchEndpointFindingByMethodAndPath() {
      GroundTruthScore score = GroundTruthScore.of(TRUTH, List.of(HEADERS_ON_CONTACT), "http");

      assertEquals(Outcome.TRUE_POSITIVE, score.outcomes().get(HEADERS_CONTACT));
    }

    @Test
    void shouldSkipEntryForAnotherScheme() {
      GroundTruthScore score = GroundTruthScore.of(TRUTH, List.of(), "http");

      assertEquals(List.of(CHECKOUT_SECURE), score.skipped());
      assertTrue(!score.outcomes().containsKey(CHECKOUT_SECURE));
    }

    @Test
    void shouldKeepEntryForTheScannedScheme() {
      GroundTruthScore score = GroundTruthScore.of(TRUTH, List.of(), "https");

      assertEquals(List.of(), score.skipped());
      assertEquals(Outcome.FALSE_NEGATIVE, score.outcomes().get(CHECKOUT_SECURE));
    }

    @Test
    void shouldListFindingWithoutEntryAsNotInManifest() {
      GroundTruthScore score = GroundTruthScore.of(TRUTH, List.of(HEADERS_ON_HOST), "http");

      assertEquals(List.of(HEADERS_ON_HOST), score.notInManifest());
    }
  }

  @Nested
  class MetricsByType {

    @Test
    void shouldCountOutcomesPerType() {
      GroundTruthScore score =
          GroundTruthScore.of(TRUTH, List.of(SQLI_ON_ERROR, HTTPONLY_ON_THEME), "http");

      assertEquals(
          List.of(
              new Metrics(HTTPONLY, 0, 1, 1, 0),
              new Metrics(HEADERS, 0, 0, 1, 0),
              new Metrics(SQLI, 1, 0, 0, 1)),
          score.metricsByType());
    }

    @Test
    void shouldCountFindingNotInManifestAsFalsePositiveOfItsType() {
      GroundTruthScore score = GroundTruthScore.of(TRUTH, List.of(HEADERS_ON_HOST), "http");

      Metrics headers =
          score.metricsByType().stream()
              .filter(m -> m.type().equals(HEADERS))
              .findFirst()
              .orElseThrow();
      assertEquals(new Metrics(HEADERS, 0, 1, 1, 0), headers);
    }
  }

  @Nested
  class Total {

    @Test
    void shouldSumAllTypes() {
      GroundTruthScore score =
          GroundTruthScore.of(
              TRUTH, List.of(SQLI_ON_ERROR, HTTPONLY_ON_THEME, HEADERS_ON_HOST), "http");

      assertEquals(new Metrics("TOTAL", 1, 2, 2, 1), score.total());
    }
  }
}
