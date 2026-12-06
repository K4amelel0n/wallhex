package wallhex.evaluation;

public record Endpoint(String method, String path) {

  public Endpoint {
    if (method == null || method.isBlank()) {
      throw new IllegalArgumentException("method must not be blank");
    }
    if (path == null || path.isBlank()) {
      throw new IllegalArgumentException("path must not be blank");
    }
  }
}
