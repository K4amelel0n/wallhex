package wallhex.engine.rule;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import wallhex.engine.finding.FindingCollector;
import wallhex.engine.finding.Vuln;
import wallhex.engine.http.Http;

public class RuleRegistry {

  private final Map<Class<? extends Annotation>, List<Handler>> byPhase = new HashMap<>();

  public RuleRegistry(List<Rule> rules, Http http, FindingCollector collector) {
    for (Rule rule : rules) {
      shouldHaveVulnAnnotation(rule);
      shouldBePublicClass(rule);
      rule.bind(http, collector);

      List<Method> sortedMethods =
          Arrays.stream(rule.getClass().getDeclaredMethods())
              .sorted(Comparator.comparing(Method::getName))
              .toList();

      for (Method method : sortedMethods) {
        Annotation annotation = phaseAnnotationOf(method, rule);
        if (annotation == null) {
          continue;
        }
        shouldBePublic(method, rule);
        shouldMatchSignature(method, annotation, rule);
        byPhase
            .computeIfAbsent(annotation.annotationType(), phase -> new ArrayList<>())
            .add(new Handler(rule, method, annotation));
      }
    }
  }

  public List<Handler> handlersFor(Class<? extends Annotation> phase) {
    return List.copyOf(byPhase.getOrDefault(phase, List.of()));
  }

  private Annotation phaseAnnotationOf(Method method, Rule rule) {
    List<Annotation> found =
        Stream.of(method.getAnnotations())
            .filter(a -> a.annotationType().isAnnotationPresent(Phase.class))
            .toList();

    if (found.size() == 1) {
      return found.getFirst();
    }
    if (found.size() > 1) {
      throw new IllegalStateException(nameOf(method, rule) + " has more than one phase annotation");
    }
    return null;
  }

  private void shouldHaveVulnAnnotation(Rule rule) {
    if (!rule.getClass().isAnnotationPresent(Vuln.class)) {
      throw new IllegalStateException(rule.getClass().getName() + " has no @Vuln");
    }
  }

  private void shouldBePublicClass(Rule rule) {
    if (!Modifier.isPublic(rule.getClass().getModifiers())) {
      throw new IllegalStateException(rule.getClass().getName() + " must be a public class");
    }
  }

  private void shouldBePublic(Method method, Rule rule) {
    if (!Modifier.isPublic(method.getModifiers())) {
      throw new IllegalStateException(nameOf(method, rule) + " must be public");
    }
  }

  private void shouldMatchSignature(Method method, Annotation annotation, Rule rule) {
    Class<?>[] expected = annotation.annotationType().getAnnotation(Phase.class).parameters();
    Class<?>[] actual = method.getParameterTypes();
    if (!Arrays.equals(expected, actual)) {
      throw new IllegalStateException(
          nameOf(method, rule)
              + " with @"
              + annotation.annotationType().getSimpleName()
              + " expects "
              + simpleNames(expected)
              + " but has "
              + simpleNames(actual));
    }
  }

  private String nameOf(Method method, Rule rule) {
    return rule.getClass().getName() + "." + method.getName();
  }

  private List<String> simpleNames(Class<?>[] classes) {
    return Arrays.stream(classes).map(Class::getSimpleName).toList();
  }
}
