package wallhex.crawler.browser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.microsoft.playwright.BrowserContext;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

public class JsScriptDiscoverFormsTest extends PlaywrightPageTest {

  @Override
  protected void configureContext(BrowserContext context) {
    context.addInitScript(JsScript.COMMON.source());
  }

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

  @Nested
  class Selector {

    @Test
    void shouldLocateFormById() {
      var form = discover("<form id=\"login\"></form>").getFirst();

      assertEquals("form[id=\"login\"]", form.get("selector"));
    }

    @Test
    void shouldFallBackToPathWhenFormsHaveNoAttributes() {
      var forms = discover("<form></form><form></form>");

      assertEquals("form:nth-of-type(1)", forms.get(0).get("selector"));
      assertEquals("form:nth-of-type(2)", forms.get(1).get("selector"));
    }
  }

  @Nested
  class Submit {

    @Test
    void shouldFindButtonWithoutType() {
      var form = discover("<form id=\"f\"><button id=\"go\">Send</button></form>").getFirst();

      assertEquals(Map.of("selector", "button[id=\"go\"]", "text", "Send"), form.get("submit"));
    }

    @Test
    void shouldFindButtonWithTypeSubmit() {
      var form =
          discover("<form id=\"f\"><button type=\"submit\" id=\"go\">Send</button></form>")
              .getFirst();

      assertEquals("button[id=\"go\"]", submitSelector(form));
    }

    @Test
    void shouldFindInputSubmitAndReadItsValueAsText() {
      var form =
          discover("<form id=\"f\"><input type=\"submit\" id=\"go\" value=\"Send\"></form>")
              .getFirst();

      assertEquals(Map.of("selector", "input[id=\"go\"]", "text", "Send"), form.get("submit"));
    }

    @Test
    void shouldFindButtonOutsideFormAssociatedByFormAttribute() {
      var form =
          discover(
                  """
                  <form id="f"></form>
                  <button form="f" id="go">Send</button>
                  """)
              .getFirst();

      assertEquals("button[id=\"go\"]", submitSelector(form));
    }

    @Test
    void shouldSkipButtonsThatDoNotSubmit() {
      var form =
          discover(
                  """
                  <form id="f">
                    <button type="button" id="a">Plain</button>
                    <button type="reset" id="b">Reset</button>
                    <button type="submit" id="go">Send</button>
                  </form>
                  """)
              .getFirst();

      assertEquals("button[id=\"go\"]", submitSelector(form));
    }

    @Test
    void shouldReturnNullWithoutSubmitControl() {
      var form = discover("<form id=\"f\"><input name=\"q\"></form>").getFirst();

      assertNull(form.get("submit"));
    }

    @SuppressWarnings("unchecked")
    private String submitSelector(Map<String, Object> form) {
      return (String) ((Map<String, Object>) form.get("submit")).get("selector");
    }
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> discover(String html) {
    page.navigate(htmlUrl(html));
    return (List<Map<String, Object>>)
        page.locator("form").evaluateAll(JsScript.DISCOVER_FORMS.source());
  }
}
