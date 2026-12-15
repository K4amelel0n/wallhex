package wallhex.engine.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

public class ReflectionContextTest {

  private static final String TOKEN = "wlhx1a2b3c4d";

  @Nested
  class Find {

    static Stream<Arguments> singleReflections() {
      return Stream.of(
          Arguments.of("text", "<p>Results for: " + TOKEN + "</p>", ReflectionContext.TEXT),
          Arguments.of(
              "double-quoted attribute",
              "<input type=\"text\" name=\"q\" value=\"" + TOKEN + "\">",
              ReflectionContext.ATTRIBUTE_DOUBLE_QUOTED),
          Arguments.of(
              "single-quoted attribute",
              "<input type=\"text\" name=\"q\" value='" + TOKEN + "'>",
              ReflectionContext.ATTRIBUTE_SINGLE_QUOTED),
          Arguments.of(
              "script string",
              "<script nonce=\"abc\">\n  var searchTerm = \"" + TOKEN + "\";\n</script>",
              ReflectionContext.SCRIPT),
          Arguments.of(
              "text after a closed script",
              "<script src=\"/js/app.js\"></script><p>" + TOKEN + "</p>",
              ReflectionContext.TEXT),
          Arguments.of(
              "script src attribute",
              "<script src='" + TOKEN + "'></script>",
              ReflectionContext.ATTRIBUTE_SINGLE_QUOTED),
          Arguments.of(
              "script string after a less-than operator",
              "<script>if (a < b) { var q = \"" + TOKEN + "\"; }</script>",
              ReflectionContext.SCRIPT),
          Arguments.of(
              "uppercase script tag",
              "<SCRIPT>var q = \"" + TOKEN + "\";</SCRIPT>",
              ReflectionContext.SCRIPT));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("singleReflections")
    void shouldDetectContext(String name, String body, ReflectionContext expected) {
      assertThat(ReflectionContext.find(body, TOKEN)).containsExactly(expected);
    }

    @Test
    void shouldCollectEveryContextOfRepeatedToken() {
      String body =
          "<input value=\""
              + TOKEN
              + "\"><p>Results for: "
              + TOKEN
              + "</p>"
              + "<script>var q = \""
              + TOKEN
              + "\";</script>";

      assertThat(ReflectionContext.find(body, TOKEN))
          .containsExactlyInAnyOrder(
              ReflectionContext.ATTRIBUTE_DOUBLE_QUOTED,
              ReflectionContext.TEXT,
              ReflectionContext.SCRIPT);
    }

    @Test
    void shouldSkipUnquotedAttribute() {
      assertThat(ReflectionContext.find("<input value=" + TOKEN + ">", TOKEN)).isEmpty();
    }

    @Test
    void shouldReturnNothingWhenTokenIsAbsent() {
      assertThat(ReflectionContext.find("<p>No results.</p>", TOKEN)).isEmpty();
    }
  }

  @Nested
  class Payloads {

    static Stream<Arguments> payloads() {
      return Stream.of(
          Arguments.of(ReflectionContext.SCRIPT, List.of(TOKEN + "</script>", TOKEN + "\"")),
          Arguments.of(ReflectionContext.ATTRIBUTE_DOUBLE_QUOTED, List.of(TOKEN + "\"")),
          Arguments.of(ReflectionContext.ATTRIBUTE_SINGLE_QUOTED, List.of(TOKEN + "'")),
          Arguments.of(ReflectionContext.TEXT, List.of("<" + TOKEN + ">")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("payloads")
    void shouldBuildPayloadsAroundToken(ReflectionContext context, List<String> expected) {
      assertThat(context.payloads(TOKEN)).isEqualTo(expected);
    }
  }
}
