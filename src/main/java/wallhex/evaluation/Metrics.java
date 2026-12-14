package wallhex.evaluation;

import java.util.OptionalDouble;

public record Metrics(
    String type, int truePositives, int falsePositives, int falseNegatives, int trueNegatives) {

  public OptionalDouble precision() {
    return ratio(truePositives, truePositives + falsePositives);
  }

  public OptionalDouble recall() {
    return ratio(truePositives, truePositives + falseNegatives);
  }

  Metrics plus(Metrics other, String sumType) {
    return new Metrics(
        sumType,
        truePositives + other.truePositives,
        falsePositives + other.falsePositives,
        falseNegatives + other.falseNegatives,
        trueNegatives + other.trueNegatives);
  }

  private static OptionalDouble ratio(int numerator, int denominator) {
    return denominator == 0
        ? OptionalDouble.empty()
        : OptionalDouble.of((double) numerator / denominator);
  }
}
