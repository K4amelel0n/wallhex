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
  class StateCount {

    @Test
    void shouldCountRootInNewGraph() {
      assertEquals(1, graph.stateCount());
    }

    @Test
    void shouldCountEachNewTargetOnce() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);
      graph.registerTransition(ROOT, click("#products"), PRODUCTS);

      assertEquals(3, graph.stateCount());
    }

    @Test
    void shouldNotCountKnownTargetAgain() {
      graph.registerTransition(ROOT, click("#menu"), MENU_OPEN);
      graph.registerTransition(ROOT, click("#menu-again"), MENU_OPEN);

      assertEquals(2, graph.stateCount());
    }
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

    private static final String HOME = "https://example.com/home";
    private static final String SHOP = "https://example.com/shop";

    private final StateFingerprint s1 = state(HOME, "#s1");
    private final StateFingerprint s2 = state(HOME, "#s2");
    private final StateFingerprint s3 = state(HOME, "#s3");
    private final StateFingerprint s4 = state(HOME, "#s4");

    private List<String> selectorsOf(StateFingerprint target) {
      return graph.replayPlan(target).actions().stream().map(ElementTarget::selector).toList();
    }

    @Nested
    class FromRoot {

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
      void shouldStartFromRootUrlWhenNoUrlChanged() {
        graph.registerTransition(ROOT, click("#a"), s1);

        assertEquals(ROOT.url(), graph.replayPlan(s1).startUrl());
      }

      @Test
      void shouldReturnSingleActionForDirectChild() {
        graph.registerTransition(ROOT, click("#a"), s1);

        assertEquals(List.of("#a"), selectorsOf(s1));
      }

      @Test
      void shouldReturnActionsInOrderFromRoot() {
        graph.registerTransition(ROOT, click("#a"), s1);
        graph.registerTransition(s1, click("#b"), s2);

        assertEquals(List.of("#a", "#b"), selectorsOf(s2));
      }

      @Test
      void shouldChooseShortestOfTwoPaths() {
        graph.registerTransition(ROOT, click("#long1"), s1);
        graph.registerTransition(s1, click("#long2"), s2);
        graph.registerTransition(s2, click("#long3"), s4);
        graph.registerTransition(ROOT, click("#short1"), s3);
        graph.registerTransition(s3, click("#short2"), s4);

        assertEquals(List.of("#short1", "#short2"), selectorsOf(s4));
      }

      @Test
      void shouldKeepFirstOfParallelTransitionsAndIgnoreCycleToRoot() {
        graph.registerTransition(ROOT, click("#x"), s1);
        graph.registerTransition(ROOT, click("#w"), s1);
        graph.registerTransition(s1, click("#y"), ROOT);
        graph.registerTransition(s1, click("#z"), s2);

        assertEquals(List.of("#x", "#z"), selectorsOf(s2));
      }

      @Test
      void shouldNotLoopOnCycleBetweenNonRootStates() {
        graph.registerTransition(ROOT, click("#a"), s1);
        graph.registerTransition(s1, click("#b"), s2);
        graph.registerTransition(s2, click("#back"), s1);
        graph.registerTransition(s1, click("#refresh"), s1);
        graph.registerTransition(s2, click("#c"), s3);

        assertEquals(List.of("#a", "#b", "#c"), selectorsOf(s3));
      }

      @Test
      void shouldFindStateGivenAsEqualCopy() {
        graph.registerTransition(ROOT, click("#a"), s1);
        var s1Copy = state(HOME, "#s1");

        assertEquals(List.of("#a"), selectorsOf(s1Copy));
      }

      @Test
      void shouldRejectUnknownState() {
        assertThrows(IllegalArgumentException.class, () -> graph.replayPlan(s1));
      }

      @Test
      void shouldIgnoreMarkOnRoot() {
        graph.registerTransition(ROOT, click("#a"), s1);
        graph.markNotUrlAddressable(ROOT);

        var plan = graph.replayPlan(s1);

        assertEquals(ROOT.url(), plan.startUrl());
        assertEquals(List.of("#a"), selectorsOf(s1));
      }
    }

    @Nested
    class FromUrlAddressableState {

      @Test
      void shouldStartFromTargetUrlWhenUrlChangedOnArrival() {
        graph.registerTransition(ROOT, click("#products"), PRODUCTS);

        var plan = graph.replayPlan(PRODUCTS);

        assertEquals(PRODUCTS.url(), plan.startUrl());
        assertTrue(plan.actions().isEmpty());
      }

      @Test
      void shouldStartFromNearestUrlAddressableAncestor() {
        var shopList = state(SHOP, "#list");
        var shopItem = state(SHOP, "#item");
        graph.registerTransition(ROOT, click("#menu"), s1);
        graph.registerTransition(s1, click("#shop"), shopList);
        graph.registerTransition(shopList, click("#open"), shopItem);

        var plan = graph.replayPlan(shopItem);

        assertEquals(SHOP, plan.startUrl());
        assertEquals(List.of("#open"), selectorsOf(shopItem));
      }

      @Test
      void shouldStartFromCandidateOffTheShortestPathFromRoot() {
        var shopP = state(SHOP, "#p");
        var shopQ = state(SHOP, "#q");
        var shopZ = state(SHOP, "#z");
        var shopT = state(SHOP, "#t");
        graph.registerTransition(ROOT, click("#toP"), shopP);
        graph.registerTransition(shopP, click("#toQ"), shopQ);
        graph.registerTransition(shopQ, click("#toT"), shopT);
        graph.registerTransition(ROOT, click("#toM"), s1);
        graph.registerTransition(s1, click("#toN"), s2);
        graph.registerTransition(s2, click("#toZ"), shopZ);
        graph.registerTransition(shopZ, click("#zToT"), shopT);

        var plan = graph.replayPlan(shopT);

        assertEquals(SHOP, plan.startUrl());
        assertEquals(List.of("#zToT"), selectorsOf(shopT));
      }

      @Test
      void shouldPreferRootWhenRootAndCandidateTie() {
        var away = state("https://example.com/away", "#away");
        var homeAgain = state(HOME, "#again");
        var target = state(HOME, "#target");
        graph.registerTransition(ROOT, click("#toAway"), away);
        graph.registerTransition(away, click("#toHome"), homeAgain);
        graph.registerTransition(homeAgain, click("#viaCandidate"), target);
        graph.registerTransition(ROOT, click("#direct"), target);

        assertEquals(List.of("#direct"), selectorsOf(target));
      }

      @Test
      void shouldBreakTieBetweenCandidatesByRegistrationOrder() {
        var first = state(SHOP, "#first");
        var second = state(SHOP, "#second");
        var target = state(SHOP, "#target");
        graph.registerTransition(ROOT, click("#toFirst"), first);
        graph.registerTransition(ROOT, click("#toSecond"), second);
        graph.registerTransition(first, click("#viaFirst"), target);
        graph.registerTransition(second, click("#viaSecond"), target);

        assertEquals(List.of("#viaFirst"), selectorsOf(target));
      }
    }

    @Nested
    class StartState {

      @Test
      void shouldBeRootForRoot() {
        assertEquals(ROOT, graph.replayPlan(ROOT).startState());
      }

      @Test
      void shouldBeRootWhenNoUrlChanged() {
        graph.registerTransition(ROOT, click("#a"), s1);

        assertEquals(ROOT, graph.replayPlan(s1).startState());
      }

      @Test
      void shouldBeTargetItselfWhenUrlChangedOnArrival() {
        graph.registerTransition(ROOT, click("#products"), PRODUCTS);

        assertEquals(PRODUCTS, graph.replayPlan(PRODUCTS).startState());
      }

      @Test
      void shouldBeNearestUrlAddressableAncestor() {
        var shopList = state(SHOP, "#list");
        var shopItem = state(SHOP, "#item");
        graph.registerTransition(ROOT, click("#shop"), shopList);
        graph.registerTransition(shopList, click("#open"), shopItem);

        assertEquals(shopList, graph.replayPlan(shopItem).startState());
      }

      @Test
      void shouldBeRootWhenCandidateIsMarkedNotUrlAddressable() {
        var pageA = state("https://example.com/a", "#a");
        var pageB = state("https://example.com/a", "#b");
        graph.registerTransition(ROOT, click("#toA"), pageA);
        graph.registerTransition(pageA, click("#toB"), pageB);
        graph.markNotUrlAddressable(pageA);

        assertEquals(ROOT, graph.replayPlan(pageB).startState());
      }

      @Test
      void shouldHaveSameUrlAsStartUrl() {
        var shopList = state(SHOP, "#list");
        var shopItem = state(SHOP, "#item");
        graph.registerTransition(ROOT, click("#shop"), shopList);
        graph.registerTransition(shopList, click("#open"), shopItem);

        var plan = graph.replayPlan(shopItem);

        assertEquals(plan.startUrl(), plan.startState().url());
      }
    }

    @Nested
    class WithStatesMarkedNotUrlAddressable {

      private final StateFingerprint pageA = state("https://example.com/a", "#a");
      private final StateFingerprint pageB = state("https://example.com/a", "#b");

      @BeforeEach
      void registerPath() {
        graph.registerTransition(ROOT, click("#toA"), pageA);
        graph.registerTransition(pageA, click("#toB"), pageB);
      }

      @Test
      void shouldStartFromCandidateWhenNotMarked() {
        var plan = graph.replayPlan(pageB);

        assertEquals(pageA.url(), plan.startUrl());
        assertEquals(List.of("#toB"), selectorsOf(pageB));
      }

      @Test
      void shouldNotStartFromMarkedState() {
        graph.markNotUrlAddressable(pageA);

        assertEquals(ROOT.url(), graph.replayPlan(pageB).startUrl());
      }

      @Test
      void shouldStillWalkThroughMarkedState() {
        graph.markNotUrlAddressable(pageA);

        assertEquals(List.of("#toA", "#toB"), selectorsOf(pageB));
      }

      @Test
      void shouldReplayMarkedTargetFromRoot() {
        graph.markNotUrlAddressable(pageA);

        var plan = graph.replayPlan(pageA);

        assertEquals(ROOT.url(), plan.startUrl());
        assertEquals(List.of("#toA"), selectorsOf(pageA));
      }
    }
  }

  @Nested
  class RootReplayPlan {

    private final StateFingerprint pageA = state("https://example.com/a", "#a");
    private final StateFingerprint pageB = state("https://example.com/b", "#b");
    private final StateFingerprint pageC = state("https://example.com/b", "#c");

    @BeforeEach
    void registerPath() {
      graph.registerTransition(ROOT, click("#toA"), pageA);
      graph.registerTransition(pageA, click("#toB"), pageB);
      graph.registerTransition(pageB, click("#toC"), pageC);
    }

    private List<String> selectorsOf(StateFingerprint target) {
      return graph.rootReplayPlan(target).actions().stream().map(ElementTarget::selector).toList();
    }

    @Test
    void shouldReturnNoActionsForRoot() {
      var plan = graph.rootReplayPlan(ROOT);

      assertEquals(ROOT, plan.startState());
      assertTrue(plan.actions().isEmpty());
    }

    @Test
    void shouldStartFromRootEvenWhenUrlAddressableStateExists() {
      var plan = graph.rootReplayPlan(pageC);

      assertEquals(ROOT, plan.startState());
      assertEquals(ROOT.url(), plan.startUrl());
      assertEquals(List.of("#toA", "#toB", "#toC"), selectorsOf(pageC));
    }

    @Test
    void shouldDifferFromReplayPlanWhenNearerEntryExists() {
      assertEquals(pageB, graph.replayPlan(pageC).startState());
      assertEquals(ROOT, graph.rootReplayPlan(pageC).startState());
    }

    @Test
    void shouldIgnoreMarkedStates() {
      graph.markNotUrlAddressable(pageB);

      assertEquals(ROOT, graph.rootReplayPlan(pageC).startState());
      assertEquals(pageA, graph.replayPlan(pageC).startState());
    }

    @Test
    void shouldRejectUnknownState() {
      assertThrows(IllegalArgumentException.class, () -> graph.rootReplayPlan(PRODUCT));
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
