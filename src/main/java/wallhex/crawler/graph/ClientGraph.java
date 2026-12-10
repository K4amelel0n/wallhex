package wallhex.crawler.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import wallhex.crawler.browser.ElementTarget;
import wallhex.crawler.util.UrlNormalizer;

public class ClientGraph {

  private record ComponentKey(String pageUrl, String identityKey) {}

  private record NavigationEdge(String fromUrl, ComponentKey via, String toUrl) {}

  private record CausalEdge(ComponentKey cause, ComponentKey revealed) {}

  private final Map<String, String> pages = new LinkedHashMap<>();
  private final Map<ComponentKey, ElementTarget> components = new LinkedHashMap<>();
  private final Set<NavigationEdge> navigationEdges = new LinkedHashSet<>();
  private final Set<CausalEdge> causalEdges = new LinkedHashSet<>();
  private final Map<ComponentKey, ComponentKey> primaryCause = new LinkedHashMap<>();

  public ClientGraph(String rootUrl) {
    addPage(rootUrl);
  }

  public boolean addPage(String url) {
    return pages.putIfAbsent(UrlNormalizer.normalizeUrl(url), url == null ? "" : url) == null;
  }

  public boolean addComponent(String pageUrl, ElementTarget target) {
    addPage(pageUrl);
    ComponentKey key = key(pageUrl, target);
    if (components.containsKey(key)) {
      return false;
    }
    components.put(key, target);
    return true;
  }

  public void addNavigationEdge(String fromUrl, ElementTarget via, String toUrl) {
    addComponent(fromUrl, via);
    addPage(toUrl);
    navigationEdges.add(
        new NavigationEdge(
            UrlNormalizer.normalizeUrl(fromUrl),
            key(fromUrl, via),
            UrlNormalizer.normalizeUrl(toUrl)));
  }

  public void addCausalEdge(String pageUrl, ElementTarget cause, ElementTarget revealed) {
    addComponent(pageUrl, cause);
    addComponent(pageUrl, revealed);
    ComponentKey causeKey = key(pageUrl, cause);
    ComponentKey revealedKey = key(pageUrl, revealed);
    if (causeKey.equals(revealedKey)) {
      return;
    }
    causalEdges.add(new CausalEdge(causeKey, revealedKey));
    if (!isSelfOrAncestor(revealedKey, causeKey)) {
      primaryCause.putIfAbsent(revealedKey, causeKey);
    }
  }

  private boolean isSelfOrAncestor(ComponentKey candidate, ComponentKey component) {
    ComponentKey current = component;
    while (current != null) {
      if (current.equals(candidate)) {
        return true;
      }
      current = primaryCause.get(current);
    }
    return false;
  }

  public ReplayPath replayPathTo(String pageUrl, ElementTarget target) {
    ComponentKey current = key(pageUrl, target);
    if (!components.containsKey(current)) {
      throw new IllegalArgumentException("Unknown component: " + pageUrl + " " + target);
    }

    List<ElementTarget> actions = new ArrayList<>();
    Set<ComponentKey> visited = new HashSet<>();
    visited.add(current);
    ComponentKey parent = primaryCause.get(current);
    while (parent != null) {
      if (!visited.add(parent)) {
        throw new IllegalStateException("Causal cycle at component: " + parent);
      }
      actions.add(components.get(parent));
      parent = primaryCause.get(parent);
    }
    Collections.reverse(actions);
    return new ReplayPath(pages.get(UrlNormalizer.normalizeUrl(pageUrl)), actions);
  }

  public ReplayPath replayPathToPage(String pageUrl) {
    String startUrl = pages.get(UrlNormalizer.normalizeUrl(pageUrl));
    if (startUrl == null) {
      throw new IllegalArgumentException("Unknown page: " + pageUrl);
    }
    return new ReplayPath(startUrl, List.of());
  }

  public int pageCount() {
    return pages.size();
  }

  public int componentCount() {
    return components.size();
  }

  public boolean hasPage(String url) {
    return pages.containsKey(UrlNormalizer.normalizeUrl(url));
  }

  public boolean hasComponent(String pageUrl, ElementTarget target) {
    return components.containsKey(key(pageUrl, target));
  }

  private static ComponentKey key(String pageUrl, ElementTarget target) {
    return new ComponentKey(UrlNormalizer.normalizeUrl(pageUrl), target.identityKey());
  }
}
