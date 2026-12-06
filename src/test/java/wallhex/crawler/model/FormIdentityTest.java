package wallhex.crawler.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class FormIdentityTest {

  private static final String ACTION = "https://example.com/login";
  private static final String URLENCODED = "application/x-www-form-urlencoded";
  private static final FieldConstraints NONE =
      new FieldConstraints(null, null, null, null, null, null);

  private static FormField field(String name, String type, String value, List<String> options) {
    return new FormField(name, type, false, value, NONE, options);
  }

  private static FormField text(String name) {
    return field(name, "text", null, List.of());
  }

  private static FormTarget form(String action, String method, FormField... fields) {
    return new FormTarget(action, method, URLENCODED, List.of(fields), null, null);
  }

  private static String key(FormTarget form) {
    return FormIdentity.identityKey(form);
  }

  @Nested
  class IdentityKey {

    @Test
    void shouldIgnoreFieldValues() {
      var first = form(ACTION, "post", field("csrf", "hidden", "a1b2", List.of()));
      var second = form(ACTION, "post", field("csrf", "hidden", "z9y8", List.of()));

      assertEquals(key(first), key(second));
    }

    @Test
    void shouldIgnoreFieldOrder() {
      assertEquals(
          key(form(ACTION, "post", text("email"), text("password"))),
          key(form(ACTION, "post", text("password"), text("email"))));
    }

    @Test
    void shouldIgnoreSelectorAndSubmitControl() {
      var plain = form(ACTION, "post", text("email"));
      var located =
          new FormTarget(
              ACTION,
              "post",
              URLENCODED,
              List.of(text("email")),
              "form[id=\"login\"]",
              new SubmitControl("button", "Log in"));

      assertEquals(key(plain), key(located));
    }

    @Test
    void shouldIgnoreActionQueryValues() {
      assertEquals(
          key(form(ACTION + "?session=1", "post", text("email"))),
          key(form(ACTION + "?session=2", "post", text("email"))));
    }

    @Test
    void shouldIgnoreOptionOrder() {
      var first = field("role", "select", null, List.of("user", "admin"));
      var second = field("role", "select", null, List.of("admin", "user"));

      assertEquals(key(form(ACTION, "post", first)), key(form(ACTION, "post", second)));
    }

    @Test
    void shouldDifferByAction() {
      assertNotEquals(
          key(form(ACTION, "post", text("email"))),
          key(form("https://example.com/register", "post", text("email"))));
    }

    @Test
    void shouldDifferByActionQueryParameterName() {
      assertNotEquals(
          key(form(ACTION + "?a=1", "post", text("email"))),
          key(form(ACTION + "?b=1", "post", text("email"))));
    }

    @Test
    void shouldDifferByMethod() {
      assertNotEquals(
          key(form(ACTION, "post", text("email"))), key(form(ACTION, "get", text("email"))));
    }

    @Test
    void shouldDifferByFieldName() {
      assertNotEquals(
          key(form(ACTION, "post", text("email"))), key(form(ACTION, "post", text("login"))));
    }

    @Test
    void shouldDifferByFieldType() {
      assertNotEquals(
          key(form(ACTION, "post", field("email", "text", null, List.of()))),
          key(form(ACTION, "post", field("email", "email", null, List.of()))));
    }

    @Test
    void shouldDifferByOptions() {
      var first = field("role", "select", null, List.of("user"));
      var second = field("role", "select", null, List.of("user", "admin"));

      assertNotEquals(key(form(ACTION, "post", first)), key(form(ACTION, "post", second)));
    }

    @Test
    void shouldNotMixFieldBoundaries() {
      assertNotEquals(
          key(form(ACTION, "post", text("ab"), text("c"))),
          key(form(ACTION, "post", text("a"), text("bc"))));
    }
  }
}
