package wallhex.crawler.browser;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

public class JsScriptDiscoverFormsTest extends PlaywrightPageTest {

  @Nested
  class Form {

    @Test
    void shouldReturnNothingWithoutForms() {
      assertEquals(List.of(), discover("<div>nothing</div>"));
    }

    @Test
    void shouldReadActionMethodAndEnctype() {
      var forms =
          discover(
              """
              <form action="https://example.com/login" method="post"
                    enctype="multipart/form-data"></form>
              """);

      assertEquals(1, forms.size());
      assertEquals("https://example.com/login", forms.getFirst().get("action"));
      assertEquals("post", forms.getFirst().get("method"));
      assertEquals("multipart/form-data", forms.getFirst().get("enctype"));
    }

    @Test
    void shouldDefaultMethodAndEnctype() {
      var form = discover("<form action=\"https://example.com/x\"></form>").getFirst();

      assertEquals("get", form.get("method"));
      assertEquals("application/x-www-form-urlencoded", form.get("enctype"));
    }

    @Test
    void shouldResolveEmptyActionToPageUrl() {
      var form = discover("<form></form>").getFirst();

      assertEquals(page.url(), form.get("action"));
    }

    @Test
    void shouldKeepDocumentOrder() {
      var forms =
          discover(
              """
              <form action="https://example.com/first"></form>
              <form action="https://example.com/second"></form>
              """);

      assertEquals(
          List.of("https://example.com/first", "https://example.com/second"),
          forms.stream().map(f -> (String) f.get("action")).toList());
    }
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> discover(String html) {
    page.navigate(htmlUrl(html));
    return (List<Map<String, Object>>)
        page.locator("form").evaluateAll(JsScript.DISCOVER_FORMS.source());
  }
}
