package wallhex.crawler.browser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ElementIdentityTest {

  private static ObservedElement button(String text) {
    return new ObservedElement(
        "button", "", false, "button", text, null, null, null, null, null, null, null);
  }

  @Nested
  class NormalizeName {
    @ParameterizedTest(name = "\"{0}\" -> \"{1}\"")
    @CsvSource({"Your Basket 0,Your Basket #", "Your Basket 15,Your Basket #", "Save,Save"})
    void shouldCollapseRunsOfDigits(String name, String expected) {
      assertEquals(expected, ElementIdentity.normalizeName(name));
    }

    @Test
    void shouldTreatNullAsEmpty() {
      assertEquals("", ElementIdentity.normalizeName(null));
    }
  }

  @Nested
  class IdentityKey {
    @Test
    void shouldIgnoreChangingNumberInName() {
      assertEquals(
          ElementIdentity.identityKey("http://x/", button("Your Basket 0")),
          ElementIdentity.identityKey("http://x/", button("Your Basket 5")));
    }

    @Test
    void shouldDifferWhenWordsDiffer() {
      assertNotEquals(
          ElementIdentity.identityKey("http://x/", button("Your Basket 0")),
          ElementIdentity.identityKey("http://x/", button("Your Wishlist 0")));
    }
  }
}
