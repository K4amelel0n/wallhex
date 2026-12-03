package wallhex.crawler.graph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import wallhex.crawler.model.ElementTarget;

public class StateGraph {

  private final StateFingerprint root;
  private final Map<StateFingerprint, Set<StateTransition>> outgoing = new LinkedHashMap<>();
  private final Set<StateFingerprint> notUrlAddressable = new HashSet<>();

  public StateGraph(StateFingerprint root) {
    this.root = root;
    outgoing.put(root, new LinkedHashSet<>());
  }

  public int stateCount() {
    return outgoing.size();
  }

  public boolean registerTransition(
      StateFingerprint from, ElementTarget action, StateFingerprint to) {
    Set<StateTransition> fromTransitions = outgoing.get(from);
    if (fromTransitions == null) {
      throw new IllegalArgumentException("Unknown source state: " + from);
    }

    boolean isNew = !outgoing.containsKey(to);
    outgoing.computeIfAbsent(to, key -> new LinkedHashSet<>());
    fromTransitions.add(new StateTransition(from, action, to));
    return isNew;
  }

  public void markNotUrlAddressable(StateFingerprint state) {
    if (!outgoing.containsKey(state)) {
      throw new IllegalArgumentException("Unknown state: " + state);
    }
    if (state.equals(root)) {
      return;
    }
    notUrlAddressable.add(state);
  }

  Set<StateTransition> transitionsFrom(StateFingerprint state) {
    Set<StateTransition> transitions = outgoing.get(state);
    if (transitions == null) {
      throw new IllegalArgumentException("Unknown state: " + state);
    }
    return Collections.unmodifiableSet(transitions);
  }

  public ReplayPlan replayPlan(StateFingerprint targetState) {
    requireKnown(targetState);

    Set<StateFingerprint> sources = new LinkedHashSet<>();
    sources.add(root);

    outgoing.values().stream()
        .flatMap(set -> set.stream())
        .filter(StateTransition::changedUrl)
        .map(transition -> transition.to())
        .filter(fingerprint -> !notUrlAddressable.contains(fingerprint))
        .forEach(sources::add);

    return planFrom(sources, targetState);
  }

  public ReplayPlan rootReplayPlan(StateFingerprint targetState) {
    requireKnown(targetState);
    return planFrom(Set.of(root), targetState);
  }

  private void requireKnown(StateFingerprint state) {
    if (!outgoing.containsKey(state)) {
      throw new IllegalArgumentException("Unknown state: " + state);
    }
  }

  private ReplayPlan planFrom(Set<StateFingerprint> sources, StateFingerprint targetState) {
    if (sources.contains(targetState))
      return new ReplayPlan(targetState, targetState.url(), new ArrayList<>());

    Queue<StateTransition> queue = new ArrayDeque<>();
    Map<StateFingerprint, StateTransition> reachedBy = new HashMap<>();

    sources.stream().forEach(source -> queue.addAll(outgoing.get(source)));

    while (!queue.isEmpty()) {

      StateTransition transition = queue.poll();
      StateFingerprint transitionTarget = transition.to();

      if (sources.contains(transitionTarget) || reachedBy.containsKey(transitionTarget)) continue;

      reachedBy.put(transitionTarget, transition);

      if (transitionTarget.equals(targetState)) break;

      queue.addAll(outgoing.get(transitionTarget));
    }

    if (!reachedBy.containsKey(targetState)) {
      throw new IllegalStateException(
          "State is not reachable from the any start state: " + targetState);
    }

    List<ElementTarget> actions = new ArrayList<>();

    StateFingerprint current = targetState;

    while (!sources.contains(current)) {
      StateTransition transition = reachedBy.get(current);
      actions.add(transition.action());
      current = transition.from();
    }

    return new ReplayPlan(current, current.url(), actions.reversed());
  }
}
