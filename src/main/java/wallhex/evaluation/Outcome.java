package wallhex.evaluation;

public enum Outcome {
  TRUE_POSITIVE,
  FALSE_POSITIVE,
  FALSE_NEGATIVE,
  TRUE_NEGATIVE;

  static Outcome of(boolean vulnerable, boolean reported) {
    if (vulnerable) {
      return reported ? TRUE_POSITIVE : FALSE_NEGATIVE;
    }
    return reported ? FALSE_POSITIVE : TRUE_NEGATIVE;
  }
}
