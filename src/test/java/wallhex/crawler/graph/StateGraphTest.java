package wallhex.crawler.graph;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.model.ElementTarget;

class StateGraphTest {

  private static final StateFingerprint ROOT = state("https://example.com/home", "#menu");
  private static final StateFingerprint MENU_OPEN =
      state("https://example.com/home", "#menu", "#settings");
  private static final StateFingerprint PRODUCTS = state("https://example.com/products", "#item");
  private static final StateFingerprint PRODUCT = state("https://example.com/products/42", "#buy");

  private StateGraph graph;

  private static StateFingerprint state(String url, String... selectors) {
    return new StateFingerprint(url, Set.of(selectors));
  }

  private static ElementTarget click(String selector) {
    return new ElementTarget(selector, "", "");
  }

  @BeforeEach
  void setUp() {
    graph = new StateGraph(ROOT);
  }

  @Nested
  class RegisterTransition {

    @Test
    void shouldReportUnknownTargetAsNew() {
      assertTrue(graph.registerTransition(ROOT, click("#menu"), MENU_OPEN));
    }

    @Test
    void shouldReportKnownTargetAsNotNew() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);

      assertFalse(graph.registerTransition(ROOT, click("#menu-again"), MENU_OPEN));
    }

    @Test
    void shouldAllowBranchingFromOneState() {
      assertTrue(graph.registerTransition(ROOT, click("#menu"), MENU_OPEN));
      assertTrue(graph.registerTransition(ROOT, click("#products"), PRODUCTS));
    }

    @Test
    void shouldReportConvergingTargetAsNotNew() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);
      graph.registerTransition(ROOT, click("#products"), PRODUCTS);

      assertTrue(graph.registerTransition(MENU_OPEN, click("#shop"), PRODUCT));
      assertFalse(graph.registerTransition(PRODUCTS, click("#item"), PRODUCT));
    }

    @Test
    void shouldNotReportCycleBackToRootAsNew() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);

      assertFalse(graph.registerTransition(MENU_OPEN, click("#close"), ROOT));
    }

    @Test
    void shouldNotReportSelfLoopAsNew() {
      assertFalse(graph.registerTransition(ROOT, click("#refresh"), ROOT));
    }

    @Test
    void shouldReportRepeatedTransitionAsNotNew() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);

      assertFalse(graph.registerTransition(ROOT, click("#menu"), MENU_OPEN));
    }

    @Test
    void shouldAcceptSourceThatWasRegisteredAsTarget() {
      graph.registerTransition(ROOT, click("#products"), PRODUCTS);

      assertTrue(graph.registerTransition(PRODUCTS, click("#item"), PRODUCT));
    }

    @Test
    void shouldRejectUnknownSource() {
      assertThrows(
          IllegalArgumentException.class,
          () -> graph.registerTransition(PRODUCTS, click("#item"), PRODUCT));
    }

    @Test
    void shouldNotRegisterTargetWhenSourceIsUnknown() {
      assertThrows(
          IllegalArgumentException.class,
          () -> graph.registerTransition(PRODUCTS, click("#item"), PRODUCT));

      assertTrue(graph.registerTransition(ROOT, click("#shop"), PRODUCT));
    }
  }

  @Nested
  class TransitionsFrom {

    @Test
    void shouldBeEmptyForStateWithoutTransitions() {
      assertTrue(graph.transitionsFrom(ROOT).isEmpty());
    }

    @Test
    void shouldReturnRegisteredTransition() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);

      assertEquals(
          Set.of(new StateTransition(ROOT, click("#menu"), MENU_OPEN)),
          graph.transitionsFrom(ROOT));
    }

    @Test
    void shouldStoreRepeatedTransitionOnce() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);

      assertEquals(1, graph.transitionsFrom(ROOT).size());
    }

    @Test
    void shouldKeepSameActionLeadingToDifferentTargets() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);
      graph.registerTransition(ROOT, click("#menu"), PRODUCTS);

      assertEquals(2, graph.transitionsFrom(ROOT).size());
    }

    @Test
    void shouldKeepDifferentActionsLeadingToSameTarget() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);
      graph.registerTransition(ROOT, click("#menu-again"), MENU_OPEN);

      assertEquals(2, graph.transitionsFrom(ROOT).size());
    }

    @Test
    void shouldKeepTransitionsOfConvergingSources() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);
      graph.registerTransition(ROOT, click("#products"), PRODUCTS);
      graph.registerTransition(MENU_OPEN, click("#shop"), PRODUCT);
      graph.registerTransition(PRODUCTS, click("#item"), PRODUCT);

      assertEquals(1, graph.transitionsFrom(MENU_OPEN).size());
      assertEquals(1, graph.transitionsFrom(PRODUCTS).size());
    }

    @Test
    void shouldKeepTransitionThatClosesCycle() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);
      graph.registerTransition(MENU_OPEN, click("#close"), ROOT);

      assertEquals(
          Set.of(new StateTransition(MENU_OPEN, click("#close"), ROOT)),
          graph.transitionsFrom(MENU_OPEN));
    }

    @Test
    void shouldNotAllowModifyingReturnedSet() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);

      assertThrows(UnsupportedOperationException.class, () -> graph.transitionsFrom(ROOT).clear());
    }

    @Test
    void shouldRejectUnknownState() {
      assertThrows(IllegalArgumentException.class, () -> graph.transitionsFrom(PRODUCT));
    }
  }

  @Nested
  class ReplayPlan {

    private List<String> selectorsOf(StateFingerprint target) {
      return graph.replayPlan(target).actions().stream().map(ElementTarget::selector).toList();
    }

    @Test
    void shouldReturnRootUrlAndNoActionsForRoot() {
      var plan = graph.replayPlan(ROOT);

      assertEquals(ROOT.url(), plan.startUrl());
      assertTrue(plan.actions().isEmpty());
    }

    @Test
    void shouldTreatEqualCopyOfRootAsRoot() {
      var rootCopy = state("https://example.com/home", "#menu");

      assertTrue(graph.replayPlan(rootCopy).actions().isEmpty());
    }

    @Test
    void shouldStartFromRootUrl() {
      graph.registerTransition(ROOT, click("#products"), PRODUCTS);

      assertEquals(ROOT.url(), graph.replayPlan(PRODUCTS).startUrl());
    }

    @Test
    void shouldReturnSingleActionForDirectChild() {
      graph.registerTransition(ROOT, click("#products"), PRODUCTS);

      assertEquals(List.of("#products"), selectorsOf(PRODUCTS));
    }

    @Test
    void shouldReturnActionsInOrderFromRoot() {
      graph.registerTransition(ROOT, click("#products"), PRODUCTS);
      graph.registerTransition(PRODUCTS, click("#item"), PRODUCT);

      assertEquals(List.of("#products", "#item"), selectorsOf(PRODUCT));
    }

    @Test
    void shouldChooseShortestOfTwoPaths() {
      var cart = state("https://example.com/cart", "#pay");
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);
      graph.registerTransition(MENU_OPEN, click("#cart"), cart);
      graph.registerTransition(cart, click("#back-to-item"), PRODUCT);
      graph.registerTransition(ROOT, click("#products"), PRODUCTS);
      graph.registerTransition(PRODUCTS, click("#item"), PRODUCT);

      assertEquals(List.of("#products", "#item"), selectorsOf(PRODUCT));
    }

    @Test
    void shouldKeepFirstOfParallelTransitionsAndIgnoreCycleToRoot() {
      graph.registerTransition(ROOT, click("#x"), PRODUCTS);
      graph.registerTransition(ROOT, click("#w"), PRODUCTS);
      graph.registerTransition(PRODUCTS, click("#y"), ROOT);
      graph.registerTransition(PRODUCTS, click("#z"), PRODUCT);

      assertEquals(List.of("#x", "#z"), selectorsOf(PRODUCT));
    }

    @Test
    void shouldNotLoopOnCycleBetweenNonRootStates() {
      graph.registerTransition(ROOT, click("#products"), PRODUCTS);
      graph.registerTransition(PRODUCTS, click("#menu"), MENU_OPEN);
      graph.registerTransition(MENU_OPEN, click("#back"), PRODUCTS);
      graph.registerTransition(PRODUCTS, click("#refresh"), PRODUCTS);
      graph.registerTransition(MENU_OPEN, click("#item"), PRODUCT);

      assertEquals(List.of("#products", "#menu", "#item"), selectorsOf(PRODUCT));
    }

    @Test
    void shouldFindStateGivenAsEqualCopy() {
      graph.registerTransition(ROOT, click("#products"), PRODUCTS);
      var productsCopy = state("https://example.com/products", "#item");

      assertEquals(List.of("#products"), selectorsOf(productsCopy));
    }

    @Test
    void shouldRejectUnknownState() {
      assertThrows(IllegalArgumentException.class, () -> graph.replayPlan(PRODUCT));
    }
  }

  @Nested
  class MarkNotUrlAddressable {

    @Test
    void shouldAcceptKnownState() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);

      assertDoesNotThrow(() -> graph.markNotUrlAddressable(MENU_OPEN));
    }

    @Test
    void shouldIgnoreRoot() {
      assertDoesNotThrow(() -> graph.markNotUrlAddressable(ROOT));
    }

    @Test
    void shouldRejectUnknownState() {
      assertThrows(IllegalArgumentException.class, () -> graph.markNotUrlAddressable(PRODUCT));
    }
  }
}
