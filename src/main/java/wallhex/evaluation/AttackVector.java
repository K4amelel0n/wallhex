package wallhex.evaluation;

public record AttackVector(Endpoint endpoint, VectorLocation location, String name) {

  public AttackVector {
    if (endpoint == null) {
      throw new IllegalArgumentException("endpoint must not be null");
    }
    if (location == null) {
      throw new IllegalArgumentException("location must not be null");
    }
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("name must not be blank");
    }
  }
}
