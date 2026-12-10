package wallhex.crawler.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.browser.ElementTarget;

class ReplayPathTest {

  private static final ElementTarget MENU = new ElementTarget("#menu", "menu", "Menu");

  @Nested
  class Constructor {

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void shouldRejectBlankStartUrl(String url) {
      assertThrows(IllegalArgumentException.class, () -> new ReplayPath(url, List.of()));
    }

    @Test
    void shouldRejectNullActions() {
      assertThrows(
          IllegalArgumentException.class, () -> new ReplayPath("https://example.com", null));
    }

    @Test
    void shouldCopyActionsDefensively() {
      List<ElementTarget> source = new ArrayList<>(List.of(MENU));
      ReplayPath path = new ReplayPath("https://example.com", source);

      source.clear();

      assertEquals(List.of(MENU), path.actions());
    }
  }
}
