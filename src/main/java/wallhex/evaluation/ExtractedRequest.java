package wallhex.evaluation;

import java.util.Set;

public record ExtractedRequest(Endpoint endpoint, Set<AttackVector> vectors) {

  public ExtractedRequest {
    if (endpoint == null) {
      throw new IllegalArgumentException("endpoint must not be null");
    }
    if (vectors == null) {
      throw new IllegalArgumentException("vectors must not be null");
    }
    vectors = Set.copyOf(vectors);
  }
}
