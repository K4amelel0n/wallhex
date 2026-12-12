package wallhex.engine.rules;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Mutation;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.Param;
import wallhex.engine.rule.Rule;

@Vuln(VulnType.SQL_INJECTION)
public class SqlInjection extends Rule {

  private static final List<String> PAYLOADS = List.of("'", "\"", "')");

  private static final List<String> ERROR_SIGNATURES =
      List.of(
          "SQLITE_ERROR",
          "SQLite3::",
          "You have an error in your SQL syntax",
          "mysqli_sql_exception",
          "syntax error at or near",
          "PSQLException",
          "Unclosed quotation mark",
          "ORA-0");

  private static final List<BooleanPair> BOOLEAN_PAIRS =
      List.of(
          new BooleanPair(" AND 1=1", " AND 1=2"), new BooleanPair("' AND '1'='1", "' AND '1'='2"));

  private static final List<TimePair> TIME_PAIRS =
      List.of(
          new TimePair("MySQL", "' AND SLEEP(5)-- ", "' AND SLEEP(0)-- "),
          new TimePair("PostgreSQL", "'; SELECT pg_sleep(5)-- ", "'; SELECT pg_sleep(0)-- "),
          new TimePair("MSSQL", "'; WAITFOR DELAY '0:0:5'-- ", "'; WAITFOR DELAY '0:0:0'-- "),
          new TimePair(
              "SQLite",
              "' AND LIKE('A',HEX(RANDOMBLOB(500000000)))-- ",
              "' AND LIKE('A',HEX(RANDOMBLOB(0)))-- "));

  private static final double BODY_LENGTH_TOLERANCE = 0.05;

  private static final Duration TIME_DELAY_THRESHOLD = Duration.ofSeconds(4);

  @Param
  public void errorBased(Sample sample, InsertionPoint point)
      throws IOException, InterruptedException {

    Exchange baseline = sample.baseline();
    for (String payload : PAYLOADS) {
      if (checkErrorBased(payload, point, baseline)) {
        return;
      }
    }
  }

  @Param
  public void booleanBased(Sample sample, InsertionPoint point)
      throws IOException, InterruptedException {

    Exchange baseline = sample.baseline();
    for (BooleanPair pair : BOOLEAN_PAIRS) {
      if (checkBooleanBased(pair, point, baseline)) {
        return;
      }
    }
  }

  private boolean checkErrorBased(String payload, InsertionPoint point, Exchange baseline)
      throws IOException, InterruptedException {
    Exchange attack =
        http().send(point.request(), Mutation.setParam(point, point.originalValue() + payload));
    FindingLocation location = new FindingLocation.Parameter(point.key());
    if (isNewSqlError(attack, baseline)) {
      report(location, attack, "SQL error after payload " + payload, 0.9);
      return true;
    }
    return false;
  }

  private boolean isNewSqlError(Exchange attack, Exchange baseline) {
    return containsSqlError(attack.response().body())
        && !containsSqlError(baseline.response().body());
  }

  private boolean containsSqlError(String body) {
    return ERROR_SIGNATURES.stream().anyMatch(body::contains);
  }

  private boolean checkBooleanBased(BooleanPair pair, InsertionPoint point, Exchange baseline)
      throws IOException, InterruptedException {
    String value = point.originalValue();
    Exchange whenTrue =
        http().send(point.request(), Mutation.setParam(point, value + pair.whenTrue()));
    Exchange whenFalse =
        http().send(point.request(), Mutation.setParam(point, value + pair.whenFalse()));
    if (similar(whenTrue, baseline) && !similar(whenFalse, baseline)) {
      report(
          new FindingLocation.Parameter(point.key()),
          whenFalse,
          "Boolean-based SQL injection with \""
              + pair.whenTrue()
              + "\" vs \""
              + pair.whenFalse()
              + "\"",
          0.7);
      return true;
    }
    return false;
  }

  @Param
  public void timeBased(Sample sample, InsertionPoint point)
      throws IOException, InterruptedException {

    Exchange baseline = sample.baseline();
    for (TimePair pair : TIME_PAIRS) {
      if (checkTimeBased(pair, point, baseline)) {
        return;
      }
    }
  }

  private boolean checkTimeBased(TimePair pair, InsertionPoint point, Exchange baseline)
      throws IOException, InterruptedException {
    String value = point.originalValue();
    Exchange delayed =
        http().send(point.request(), Mutation.setParam(point, value + pair.delayPayload()));
    Exchange control =
        http().send(point.request(), Mutation.setParam(point, value + pair.controlPayload()));
    if (isDelayed(delayed) && !isDelayed(control)) {
      report(
          new FindingLocation.Parameter(point.key()),
          delayed,
          "Time-based SQL injection (" + pair.engine() + ") with \"" + pair.delayPayload() + "\"",
          0.8);
      return true;
    }
    return false;
  }

  private boolean isDelayed(Exchange exchange) {
    return exchange.elapsed().compareTo(TIME_DELAY_THRESHOLD) >= 0;
  }

  private boolean similar(Exchange first, Exchange second) {
    if (first.response().status() != second.response().status()) {
      return false;
    }
    int firstLength = first.response().body().length();
    int secondLength = second.response().body().length();
    int longest = Math.max(firstLength, secondLength);
    if (longest == 0) {
      return true;
    }
    int difference = Math.abs(firstLength - secondLength);
    return difference <= longest * BODY_LENGTH_TOLERANCE;
  }

  private record BooleanPair(String whenTrue, String whenFalse) {}

  private record TimePair(String engine, String delayPayload, String controlPayload) {}
}
