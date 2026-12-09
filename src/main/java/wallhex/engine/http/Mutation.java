package wallhex.engine.http;

import java.util.Map;
import java.util.Objects;
import wallhex.engine.model.InsertionPoint;

public record Mutation(
    Map<String, String> addedHeaders,
    InsertionPoint point,
    String value,
    String method,
    boolean followRedirects) {

  private static final Mutation NONE = new Mutation(Map.of(), null, null, null, false);

  public Mutation {
    addedHeaders = addedHeaders == null ? Map.of() : Map.copyOf(addedHeaders);
    if ((point == null) != (value == null)) {
      throw new IllegalArgumentException("point and value must be set together");
    }
  }

  public static Mutation none() {
    return NONE;
  }

  public static Mutation setParam(InsertionPoint point, String value) {
    Objects.requireNonNull(point, "point");
    Objects.requireNonNull(value, "value");
    return new Mutation(Map.of(), point, value, null, false);
  }

  public static Mutation addHeader(String name, String value) {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(value, "value");
    return new Mutation(Map.of(name, value), null, null, null, false);
  }

  public static Mutation method(String name) {
    Objects.requireNonNull(name, "name");
    return new Mutation(Map.of(), null, null, name, false);
  }

  public Mutation followingRedirects() {
    return new Mutation(addedHeaders, point, value, method, true);
  }
}
