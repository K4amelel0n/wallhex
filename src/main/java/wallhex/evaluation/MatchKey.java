package wallhex.evaluation;

record MatchKey(
    String type, String level, String method, String path, String parameterIn, String name) {

  static final String COOKIE = "cookie";
  static final String ENDPOINT = "endpoint";
  static final String INSERTION_POINT = "insertion-point";

  static MatchKey of(GroundTruthEntry entry) {
    return switch (entry.location()) {
      case "COOKIE" -> new MatchKey(entry.vulnType(), COOKIE, null, null, null, entry.param());
      case "ENDPOINT" ->
          new MatchKey(entry.vulnType(), ENDPOINT, entry.method(), entry.path(), null, null);
      default ->
          new MatchKey(
              entry.vulnType(),
              INSERTION_POINT,
              entry.method(),
              entry.path(),
              entry.location(),
              entry.param());
    };
  }

  static MatchKey of(ReportedFinding finding) {
    return switch (finding.level()) {
      case COOKIE -> new MatchKey(finding.type(), COOKIE, null, null, null, finding.name());
      case ENDPOINT ->
          new MatchKey(finding.type(), ENDPOINT, finding.method(), finding.path(), null, null);
      case INSERTION_POINT ->
          new MatchKey(
              finding.type(),
              INSERTION_POINT,
              finding.method(),
              finding.path(),
              finding.parameterIn(),
              finding.name());
      default -> new MatchKey(finding.type(), finding.level(), null, null, null, finding.host());
    };
  }
}
