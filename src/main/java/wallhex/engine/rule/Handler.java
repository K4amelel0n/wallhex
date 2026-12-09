package wallhex.engine.rule;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;

public record Handler(Rule rule, Method method, Annotation annotation) {}
