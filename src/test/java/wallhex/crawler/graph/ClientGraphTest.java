package wallhex.crawler.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.browser.ElementTarget;

class ClientGraphTest {

  private static final String HOME = "https://example.com/home";
  private static final String PRODUCTS = "https://example.com/products";
  private static final ElementTarget MENU = target("menu");
  private static final ElementTarget SETTINGS = target("settings");
  private static final ElementTarget SUB = target("sub");

  private ClientGraph graph;

  private static ElementTarget target(String key) {
    return new ElementTarget("#" + key, key, key);
  }

  @BeforeEach
  void setUp() {
    graph = new ClientGraph(HOME);
  }

  @Nested
  class Constructor {

    @Test
    void shouldRegisterRootPage() {
      assertTrue(graph.hasPage(HOME));
      assertEquals(1, graph.pageCount());
      assertEquals(0, graph.componentCount());
    }
  }

  @Nested
  class AddPage {

    @Test
    void shouldReturnTrueForNewPage() {
      assertTrue(graph.addPage(PRODUCTS));
      assertEquals(2, graph.pageCount());
    }

    @Test
    void shouldBeIdempotent() {
      assertFalse(graph.addPage(HOME));
      assertEquals(1, graph.pageCount());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {"https://example.com/products?id=1", "https://example.com/products?id=2"})
    void shouldStripQueryValues(String url) {
      graph.addPage("https://example.com/products?id=1");

      assertFalse(graph.addPage(url));
      assertTrue(graph.hasPage("https://example.com/products?id=99"));
      assertEquals(2, graph.pageCount());
    }
  }

  @Nested
  class AddComponent {

    @Test
    void shouldReturnTrueForNewAndFalseForDuplicate() {
      assertTrue(graph.addComponent(HOME, MENU));
      assertFalse(graph.addComponent(HOME, MENU));
      assertEquals(1, graph.componentCount());
    }

    @Test
    void shouldRegisterPageAutomatically() {
      graph.addComponent(PRODUCTS, MENU);

      assertTrue(graph.hasPage(PRODUCTS));
    }

    @Test
    void shouldTreatSameIdentityKeyOnDifferentPagesAsDifferentComponents() {
      assertTrue(graph.addComponent(HOME, MENU));
      assertTrue(graph.addComponent(PRODUCTS, MENU));

      assertEquals(2, graph.componentCount());
      assertTrue(graph.hasComponent(PRODUCTS, MENU));
    }

    @Test
    void shouldTreatSameIdentityKeyWithDifferentSelectorAsSameComponent() {
      graph.addComponent(HOME, MENU);

      assertFalse(graph.addComponent(HOME, new ElementTarget("div > a", "menu", "Menu")));
    }

    @Test
    void shouldNormalizePageUrl() {
      graph.addComponent("https://example.com/home?a=1", MENU);

      assertTrue(graph.hasComponent("https://example.com/home?a=2", MENU));
    }
  }

  @Nested
  class AddNavigationEdge {

    @Test
    void shouldRegisterPagesAndComponent() {
      graph.addNavigationEdge(HOME, MENU, PRODUCTS);

      assertTrue(graph.hasPage(PRODUCTS));
      assertTrue(graph.hasComponent(HOME, MENU));
      assertEquals(2, graph.pageCount());
      assertEquals(1, graph.componentCount());
    }

    @Test
    void shouldBeIdempotent() {
      graph.addNavigationEdge(HOME, MENU, PRODUCTS);
      graph.addNavigationEdge(HOME, MENU, PRODUCTS);

      assertEquals(2, graph.pageCount());
      assertEquals(1, graph.componentCount());
    }
  }

  @Nested
  class AddCausalEdge {

    @Test
    void shouldRegisterBothComponents() {
      graph.addCausalEdge(HOME, MENU, SETTINGS);

      assertTrue(graph.hasComponent(HOME, MENU));
      assertTrue(graph.hasComponent(HOME, SETTINGS));
      assertEquals(2, graph.componentCount());
    }

    @Test
    void shouldBeIdempotent() {
      graph.addCausalEdge(HOME, MENU, SETTINGS);
      graph.addCausalEdge(HOME, MENU, SETTINGS);

      assertEquals(2, graph.componentCount());
      assertEquals(List.of(MENU), graph.replayPathTo(HOME, SETTINGS).actions());
    }
  }

  @Nested
  class ReplayPathToPage {

    @Test
    void shouldReturnPageUrlWithoutActions() {
      graph.addPage(PRODUCTS);

      ReplayPath path = graph.replayPathToPage(PRODUCTS);

      assertEquals(PRODUCTS, path.startUrl());
      assertTrue(path.actions().isEmpty());
    }

    @Test
    void shouldKeepFirstRawUrlAsStartUrl() {
      graph.addPage("https://example.com/products?id=1");

      assertEquals(
          "https://example.com/products?id=1",
          graph.replayPathToPage("https://example.com/products?id=5").startUrl());
    }

    @Test
    void shouldRejectUnknownPage() {
      assertThrows(IllegalArgumentException.class, () -> graph.replayPathToPage(PRODUCTS));
    }
  }

  @Nested
  class ReplayPathTo {

    @Test
    void shouldReturnEmptyActionsForComponentPresentOnLoad() {
      graph.addComponent(HOME, MENU);

      ReplayPath path = graph.replayPathTo(HOME, MENU);

      assertEquals(HOME, path.startUrl());
      assertTrue(path.actions().isEmpty());
    }

    @Test
    void shouldKeepFirstRawUrlAsStartUrl() {
      graph.addComponent("https://example.com/home?a=1", MENU);

      assertEquals(
          "https://example.com/home?a=1",
          graph.replayPathTo("https://example.com/home?a=5", MENU).startUrl());
    }

    @Test
    void shouldKeepQueryValuesInsideHashFragment() {
      var searchGraph = new ClientGraph("https://example.com/#/search?q=apple");
      searchGraph.addComponent("https://example.com/#/search?q=apple", MENU);

      assertEquals(
          "https://example.com/#/search?q=apple",
          searchGraph.replayPathTo("https://example.com/#/search?q=banana", MENU).startUrl());
    }

    @Test
    void shouldReturnImmediateCauseForSingleLevel() {
      graph.addCausalEdge(HOME, MENU, SETTINGS);

      assertEquals(List.of(MENU), graph.replayPathTo(HOME, SETTINGS).actions());
    }

    @Test
    void shouldReturnOutermostCauseFirstForTwoLevelChain() {
      graph.addCausalEdge(HOME, MENU, SETTINGS);
      graph.addCausalEdge(HOME, SETTINGS, SUB);

      assertEquals(List.of(MENU, SETTINGS), graph.replayPathTo(HOME, SUB).actions());
    }

    @Test
    void shouldKeepFirstCauseAsPrimaryParent() {
      ElementTarget other = target("other");
      graph.addCausalEdge(HOME, MENU, SETTINGS);
      graph.addCausalEdge(HOME, other, SETTINGS);

      assertEquals(List.of(MENU), graph.replayPathTo(HOME, SETTINGS).actions());
    }

    @Test
    void shouldIgnoreSelfCause() {
      graph.addCausalEdge(HOME, MENU, MENU);

      assertEquals(List.of(), graph.replayPathTo(HOME, MENU).actions());
    }

    @Test
    void shouldKeepCauseWhenComponentIsLaterSeenOnPageLoad() {
      graph.addCausalEdge(HOME, MENU, SETTINGS);

      assertFalse(graph.addComponent(HOME, SETTINGS));
      assertEquals(List.of(MENU), graph.replayPathTo(HOME, SETTINGS).actions());
    }

    @Test
    void shouldRejectUnknownComponent() {
      IllegalArgumentException ex =
          assertThrows(IllegalArgumentException.class, () -> graph.replayPathTo(HOME, MENU));

      assertTrue(ex.getMessage().startsWith("Unknown component: "));
    }

    @Test
    void shouldKeepPathAcyclicWhenTwoComponentsRevealEachOther() {
      graph.addCausalEdge(HOME, MENU, SETTINGS);
      graph.addCausalEdge(HOME, SETTINGS, MENU);

      assertTimeoutPreemptively(
          Duration.ofSeconds(5),
          () -> {
            assertEquals(List.of(MENU), graph.replayPathTo(HOME, SETTINGS).actions());
            assertTrue(graph.replayPathTo(HOME, MENU).actions().isEmpty());
          });
    }

    @Test
    void shouldKeepPathAcyclicWhenCycleIsLonger() {
      graph.addCausalEdge(HOME, MENU, SETTINGS);
      graph.addCausalEdge(HOME, SETTINGS, SUB);
      graph.addCausalEdge(HOME, SUB, MENU);

      assertEquals(List.of(MENU, SETTINGS), graph.replayPathTo(HOME, SUB).actions());
      assertTrue(graph.replayPathTo(HOME, MENU).actions().isEmpty());
    }

    @Test
    void shouldStillAddCauseForComponentOutsideTheCycle() {
      graph.addCausalEdge(HOME, MENU, SETTINGS);
      graph.addCausalEdge(HOME, SETTINGS, MENU);
      graph.addCausalEdge(HOME, SETTINGS, SUB);

      assertEquals(List.of(MENU, SETTINGS), graph.replayPathTo(HOME, SUB).actions());
    }
  }
}
