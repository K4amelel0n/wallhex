package wallhex.engine.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.capture.CapturedRequest;

public class InsertionPointExtractorTest {

  @Nested
  class Path {

    @Test
    void shouldIndexEveryNonEmptySegment() {
      CapturedRequest request = get("http://app.test/api//Products/42/?q=a#top");

      assertThat(extract(request, Location.PATH))
          .extracting(InsertionPoint::name, InsertionPoint::originalValue)
          .containsExactly(tuple("0", "api"), tuple("1", "Products"), tuple("2", "42"));
    }

    @Test
    void shouldGiveNoPointsForRoot() {
      assertThat(extract(get("http://app.test/"), Location.PATH)).isEmpty();
    }
  }

  @Nested
  class Query {

    @Test
    void shouldDecodeNamesAndValues() {
      CapturedRequest request = get("http://app.test/s?q=a%20b&sort=price+desc&na%6De=x");

      assertThat(extract(request, Location.QUERY))
          .extracting(InsertionPoint::name, InsertionPoint::originalValue)
          .containsExactly(tuple("q", "a b"), tuple("sort", "price desc"), tuple("name", "x"));
    }

    @Test
    void shouldUseEmptyValueWhenValueIsMissing() {
      CapturedRequest request = get("http://app.test/s?flag&empty=");

      assertThat(extract(request, Location.QUERY))
          .extracting(InsertionPoint::name, InsertionPoint::originalValue)
          .containsExactly(tuple("flag", ""), tuple("empty", ""));
    }

    @Test
    void shouldSkipPairsWithoutName() {
      CapturedRequest request = get("http://app.test/s?&=x&a=1");

      assertThat(extract(request, Location.QUERY))
          .extracting(InsertionPoint::name)
          .containsExactly("a");
    }

    @Test
    void shouldGiveNoPointsForMalformedEncoding() {
      CapturedRequest request = get("http://app.test/s?a=1&b=%zz");

      assertThat(extract(request, Location.QUERY)).isEmpty();
    }

    @Test
    void shouldIgnoreFragment() {
      CapturedRequest request = get("http://app.test/s?a=1#b=2");

      assertThat(extract(request, Location.QUERY))
          .extracting(InsertionPoint::name, InsertionPoint::originalValue)
          .containsExactly(tuple("a", "1"));
    }
  }

  @Nested
  class Form {

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "application/x-www-form-urlencoded",
          "application/x-www-form-urlencoded; charset=UTF-8",
          "Application/X-WWW-Form-Urlencoded"
        })
    void shouldParseBodyWhenContentTypeIsForm(String contentType) {
      CapturedRequest request = post("user=admin&pass=p%40ss", contentType);

      assertThat(extract(request, Location.FORM))
          .extracting(InsertionPoint::name, InsertionPoint::originalValue)
          .containsExactly(tuple("user", "admin"), tuple("pass", "p@ss"));
    }

    @Test
    void shouldGiveNoPointsForMalformedEncoding() {
      assertThat(extract(post("a=%zz", "application/x-www-form-urlencoded"), Location.FORM))
          .isEmpty();
    }
  }

  @Nested
  class Json {

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "application/json",
          "application/json; charset=utf-8",
          "application/vnd.api+json"
        })
    void shouldParseBodyWhenContentTypeIsJson(String contentType) {
      CapturedRequest request = post("{\"email\":\"a@b.c\"}", contentType);

      assertThat(extract(request, Location.JSON))
          .extracting(InsertionPoint::name, InsertionPoint::originalValue)
          .containsExactly(tuple("email", "a@b.c"));
    }

    @Test
    void shouldFlattenNestedObjectsAndArrays() {
      String body =
          """
          {"user": {"name": "ann", "age": 30},
           "items": [{"id": 7, "tags": ["x"]}, "free"],
           "active": true, "note": null, "empty": {}}
          """;

      assertThat(extract(post(body, "application/json"), Location.JSON))
          .extracting(InsertionPoint::name, InsertionPoint::originalValue)
          .containsExactly(
              tuple("user.name", "ann"),
              tuple("user.age", "30"),
              tuple("items[0].id", "7"),
              tuple("items[0].tags[0]", "x"),
              tuple("items[1]", "free"),
              tuple("active", "true"),
              tuple("note", "null"));
    }

    @Test
    void shouldIndexArrayAtRoot() {
      CapturedRequest request = post("[{\"id\": 1}, 2]", "application/json");

      assertThat(extract(request, Location.JSON))
          .extracting(InsertionPoint::name, InsertionPoint::originalValue)
          .containsExactly(tuple("[0].id", "1"), tuple("[1]", "2"));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"{\"a\":", "not json", "\"just a string\"", "42"})
    void shouldGiveNoPointsForMalformedOrScalarBody(String body) {
      assertThat(extract(post(body, "application/json"), Location.JSON)).isEmpty();
    }
  }

  @Nested
  class Body {

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"text/plain", "multipart/form-data; boundary=x", "application/xml"})
    void shouldGiveNoPointsForOtherContentType(String contentType) {
      List<InsertionPoint> points = InsertionPointExtractor.extract(post("a=1", contentType));

      assertThat(points)
          .extracting(InsertionPoint::location)
          .doesNotContain(Location.FORM, Location.JSON);
    }

    @Test
    void shouldNotSniffBodyWithoutContentType() {
      CapturedRequest request =
          new CapturedRequest("http://app.test/login", "POST", "{\"a\":1}", "fetch", Map.of());

      assertThat(InsertionPointExtractor.extract(request))
          .extracting(InsertionPoint::location)
          .doesNotContain(Location.FORM, Location.JSON);
    }
  }

  @Nested
  class Header {

    @Test
    void shouldSkipConditionalHeaders() {
      CapturedRequest request =
          new CapturedRequest(
              "http://app.test/",
              "GET",
              null,
              "fetch",
              Map.of(
                  "if-none-match", "W/\"1\"",
                  "if-modified-since", "Tue, 15 Dec 2026 10:00:00 GMT",
                  "x-kept", "1"));

      assertThat(InsertionPointExtractor.extract(request))
          .extracting(InsertionPoint::name)
          .containsExactly("x-kept");
    }

    @Test
    void shouldSkipTransportHeadersCookieAndPseudoHeaders() {
      CapturedRequest request =
          withHeaders(
              Map.of(
                  "host", "app.test",
                  "content-length", "10",
                  "connection", "keep-alive",
                  "cookie", "sid=1",
                  ":authority", "app.test",
                  "user-agent", "ua",
                  "referer", "http://app.test/",
                  "x-api-key", "k"));

      assertThat(extract(request, Location.HEADER))
          .extracting(InsertionPoint::name, InsertionPoint::originalValue)
          .containsExactly(
              tuple("referer", "http://app.test/"),
              tuple("user-agent", "ua"),
              tuple("x-api-key", "k"));
    }
  }

  @Nested
  class Cookie {

    @Test
    void shouldSplitCookieHeaderIntoPairs() {
      CapturedRequest request =
          withHeaders(Map.of("cookie", "sid=abc; lang=en;token=a=b; broken; =x"));

      assertThat(extract(request, Location.COOKIE))
          .extracting(InsertionPoint::name, InsertionPoint::originalValue)
          .containsExactly(tuple("sid", "abc"), tuple("lang", "en"), tuple("token", "a=b"));
    }

    @Test
    void shouldGiveNoPointsWithoutCookieHeader() {
      assertThat(extract(get("http://app.test/a"), Location.COOKIE)).isEmpty();
    }
  }

  @Nested
  class Extract {

    @Test
    void shouldKeepOriginalRequestInEveryPoint() {
      CapturedRequest request =
          new CapturedRequest(
              "http://app.test/p/1?id=1",
              "POST",
              "{\"a\":1}",
              "fetch",
              Map.of("content-type", "application/json", "cookie", "sid=1"));

      assertThat(InsertionPointExtractor.extract(request))
          .isNotEmpty()
          .allSatisfy(point -> assertThat(point.request()).isSameAs(request));
    }

    @Test
    void shouldListLocationsInFixedOrder() {
      CapturedRequest request =
          new CapturedRequest(
              "http://app.test/p?id=1",
              "POST",
              "a=1",
              "fetch",
              Map.of("content-type", "application/x-www-form-urlencoded", "cookie", "sid=1"));

      assertThat(InsertionPointExtractor.extract(request))
          .extracting(InsertionPoint::location)
          .containsExactly(
              Location.PATH, Location.QUERY, Location.FORM, Location.HEADER, Location.COOKIE);
    }
  }

  private static List<InsertionPoint> extract(CapturedRequest request, Location location) {
    return InsertionPointExtractor.extract(request).stream()
        .filter(point -> point.location() == location)
        .toList();
  }

  private static CapturedRequest get(String url) {
    return new CapturedRequest(url, "GET", null, "fetch");
  }

  private static CapturedRequest post(String body, String contentType) {
    return new CapturedRequest(
        "http://app.test/api", "POST", body, "fetch", Map.of("content-type", contentType));
  }

  private static CapturedRequest withHeaders(Map<String, String> headers) {
    return new CapturedRequest("http://app.test/a", "GET", null, "fetch", headers);
  }
}
