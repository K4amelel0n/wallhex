package wallhex.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.finding.FindingCollector;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Http;
import wallhex.engine.http.Mutation;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.RequestExclusions;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.Param;
import wallhex.engine.rule.Passive;
import wallhex.engine.rule.Request;
import wallhex.engine.rule.Rule;
import wallhex.engine.rule.RuleRegistry;

public class TestEngineTest {

  private static final RequestExclusions NO_EXCLUSIONS = new RequestExclusions(List.of(), Set.of());

  private final Http http = mock(Http.class);
  private final List<String> calls = new ArrayList<>();

  private TestEngine engineOf(Rule... rules) throws IOException, InterruptedException {
    when(http.send(any(CapturedRequest.class), any(Mutation.class))).thenReturn(exchange());
    return engineWithoutStubbing(rules);
  }

  private TestEngine engineWithoutStubbing(Rule... rules) {
    return new TestEngine(
        new RuleRegistry(List.of(rules), http, new FindingCollector()), NO_EXCLUSIONS, http);
  }

  @Nested
  class Run {

    @Test
    void shouldRunPhasesInOrder() throws Exception {
      TestEngine engine = engineOf(new AllPhasesRule(calls));

      engine.run(List.of(request("http://app.test/p/1?id=1")));

      assertThat(calls).containsExactly("passive", "request", "param", "param", "param");
    }

    @Test
    void shouldFinishEveryPhaseBeforeTheNextRegardlessOfRuleOrder() throws Exception {
      TestEngine engine = engineOf(new ParamRule(calls), new PassiveRule(calls));

      engine.run(List.of(request("http://app.test/p/1?id=1")));

      assertThat(calls.getFirst()).startsWith("passive");
      assertThat(calls.subList(1, calls.size())).allMatch(call -> call.startsWith("param"));
    }

    @Test
    void shouldRunSampleTasksOncePerEndpoint() throws Exception {
      TestEngine engine = engineOf(new PassiveRule(calls));

      engine.run(
          List.of(
              request("http://app.test/p/1"),
              request("http://app.test/p/2"),
              request("http://app.test/q")));

      assertThat(calls).containsExactly("passive:http://app.test/p/1", "passive:http://app.test/q");
    }

    @Test
    void shouldRunParamTasksOnlyForMatchingNames() throws Exception {
      TestEngine engine = engineOf(new IdOnlyRule(calls));

      engine.run(List.of(request("http://app.test/p/1?id=1&sort=a")));

      assertThat(calls).containsExactly("id");
    }

    @Test
    void shouldUseRequestOfThePointForParamTasks() throws Exception {
      CapturedRequest first = request("http://app.test/s?a=1");
      CapturedRequest second = request("http://app.test/s?a=1&b=2");
      TestEngine engine = engineOf(new PointRequestRule(calls));

      engine.run(List.of(first, second));

      assertThat(calls)
          .containsExactly(
              "0@http://app.test/s?a=1", "a@http://app.test/s?a=1", "b@http://app.test/s?a=1&b=2");
    }

    @Test
    void shouldSkipTasksWhoseBaselineFailed() throws Exception {
      CapturedRequest broken = request("http://app.test/a?x=1");
      CapturedRequest working = request("http://app.test/b?y=1");
      when(http.send(eq(broken), any(Mutation.class))).thenThrow(new IOException("refused"));
      when(http.send(eq(working), any(Mutation.class))).thenReturn(exchange());
      TestEngine engine = engineWithoutStubbing(new PassiveRule(calls), new ParamRule(calls));

      engine.run(List.of(broken, working));

      assertThat(calls).containsExactly("passive:http://app.test/b?y=1", "param:0", "param:y");
    }

    @Test
    void shouldCountFailedTasksAndContinue() throws Exception {
      TestEngine engine = engineOf(new ThrowingRule(), new PassiveRule(calls));

      int failed =
          engine.run(List.of(request("http://app.test/p/1"), request("http://app.test/q")));

      assertThat(failed).isEqualTo(2);
      assertThat(calls).hasSize(2);
    }

    @Test
    void shouldDoNothingForNoRequests() throws Exception {
      TestEngine engine = engineOf(new AllPhasesRule(calls));

      int failed = engine.run(List.of());

      assertThat(failed).isZero();
      assertThat(calls).isEmpty();
    }
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class AllPhasesRule extends Rule {

    private final List<String> calls;

    public AllPhasesRule(List<String> calls) {
      this.calls = calls;
    }

    @Passive
    public void passiveCheck(Sample sample) {
      calls.add("passive");
    }

    @Request
    public void requestCheck(Sample sample) {
      calls.add("request");
    }

    @Param
    public void paramCheck(Sample sample, InsertionPoint point) {
      calls.add("param");
    }
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class PassiveRule extends Rule {

    private final List<String> calls;

    public PassiveRule(List<String> calls) {
      this.calls = calls;
    }

    @Passive
    public void check(Sample sample) {
      calls.add("passive:" + sample.request().url());
    }
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class ParamRule extends Rule {

    private final List<String> calls;

    public ParamRule(List<String> calls) {
      this.calls = calls;
    }

    @Param
    public void check(Sample sample, InsertionPoint point) {
      calls.add("param:" + point.name());
    }
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class IdOnlyRule extends Rule {

    private final List<String> calls;

    public IdOnlyRule(List<String> calls) {
      this.calls = calls;
    }

    @Param(names = "id")
    public void check(Sample sample, InsertionPoint point) {
      calls.add(point.name());
    }
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class PointRequestRule extends Rule {

    private final List<String> calls;

    public PointRequestRule(List<String> calls) {
      this.calls = calls;
    }

    @Param
    public void check(Sample sample, InsertionPoint point) {
      calls.add(point.name() + "@" + sample.request().url());
    }
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class ThrowingRule extends Rule {

    @Passive
    public void check(Sample sample) {
      throw new IllegalStateException("boom");
    }
  }

  private static CapturedRequest request(String url) {
    return new CapturedRequest(url, "GET", null, "fetch");
  }

  private static Exchange exchange() {
    return new Exchange(
        new Exchange.Request("GET", URI.create("http://app.test/"), Map.of(), null),
        new Exchange.Response(200, Map.of(), "ok"),
        Duration.ZERO);
  }
}
