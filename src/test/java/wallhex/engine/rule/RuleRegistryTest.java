package wallhex.engine.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.engine.finding.Finding;
import wallhex.engine.finding.FindingCollector;
import wallhex.engine.finding.FindingLocation;
import wallhex.engine.finding.Vuln;
import wallhex.engine.finding.VulnType;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Http;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Sample;

public class RuleRegistryTest {

  private final Http http = mock(Http.class);
  private final FindingCollector collector = new FindingCollector();

  private RuleRegistry registryOf(Rule... rules) {
    return new RuleRegistry(List.of(rules), http, collector);
  }

  @Nested
  class Register {

    @Test
    void shouldAcceptValidRule() {
      assertThatCode(() -> registryOf(new ValidRule())).doesNotThrowAnyException();
    }

    @Test
    void shouldRejectWrongSignature() {
      assertThatThrownBy(() -> registryOf(new WrongSignatureRule()))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("@Param expects [Sample, InsertionPoint] but has [Sample]");
    }

    @Test
    void shouldRejectNonPublicMethod() {
      assertThatThrownBy(() -> registryOf(new NonPublicMethodRule()))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("must be public");
    }

    @Test
    void shouldRejectNonPublicClass() {
      assertThatThrownBy(() -> registryOf(new NonPublicClassRule()))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("must be a public class");
    }

    @Test
    void shouldRejectRuleWithoutVuln() {
      assertThatThrownBy(() -> registryOf(new NoVulnRule()))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("has no @Vuln");
    }

    @Test
    void shouldRejectMethodWithTwoPhases() {
      assertThatThrownBy(() -> registryOf(new TwoPhasesRule()))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("has more than one phase");
    }

    @Test
    void shouldIgnoreMethodWithoutPhase() {
      RuleRegistry registry = registryOf(new HelperMethodRule());

      assertThat(registry.handlersFor(Passive.class))
          .extracting(handler -> handler.method().getName())
          .containsExactly("passiveCheck");
    }
  }

  @Nested
  class HandlersFor {

    @Test
    void shouldReturnMethodsOfRequestedPhase() {
      RuleRegistry registry = registryOf(new ValidRule());

      assertThat(registry.handlersFor(Request.class))
          .extracting(handler -> handler.method().getName())
          .containsExactly("requestCheck");
      assertThat(registry.handlersFor(Param.class))
          .extracting(handler -> handler.method().getName())
          .containsExactly("paramCheck");
    }

    @Test
    void shouldReturnEmptyForPhaseWithoutMethods() {
      RuleRegistry registry = registryOf(new OnlyRequestRule());

      assertThat(registry.handlersFor(Passive.class)).isEmpty();
    }

    @Test
    void shouldSortMethodsByName() {
      RuleRegistry registry = registryOf(new UnorderedRule());

      assertThat(registry.handlersFor(Passive.class))
          .extracting(handler -> handler.method().getName())
          .containsExactly("a", "b", "c");
    }
  }

  @Nested
  class Report {

    @Test
    void shouldTakeTypeFromVulnAnnotation() {
      ReportingRule rule = new ReportingRule();
      registryOf(rule);

      rule.run();

      assertThat(collector.findings())
          .extracting(Finding::type)
          .containsExactly(VulnType.REFLECTED_XSS);
    }
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class ValidRule extends Rule {
    @Passive
    public void passiveCheck(Sample sample) {}

    @Request
    public void requestCheck(Sample sample) {}

    @Param
    public void paramCheck(Sample sample, InsertionPoint point) {}
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class OnlyRequestRule extends Rule {
    @Request
    public void requestCheck(Sample sample) {}
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class WrongSignatureRule extends Rule {
    @Param
    public void paramCheck(Sample sample) {}
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class NonPublicMethodRule extends Rule {
    @Passive
    void passiveCheck(Sample sample) {}
  }

  @Vuln(VulnType.SQL_INJECTION)
  static class NonPublicClassRule extends Rule {
    @Passive
    public void passiveCheck(Sample sample) {}
  }

  public static class NoVulnRule extends Rule {
    @Passive
    public void passiveCheck(Sample sample) {}
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class TwoPhasesRule extends Rule {
    @Passive
    @Request
    public void check(Sample sample) {}
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class HelperMethodRule extends Rule {
    @Passive
    public void passiveCheck(Sample sample) {}

    public void helper(Sample sample) {}
  }

  @Vuln(VulnType.SQL_INJECTION)
  public static class UnorderedRule extends Rule {
    @Passive
    public void c(Sample sample) {}

    @Passive
    public void a(Sample sample) {}

    @Passive
    public void b(Sample sample) {}
  }

  @Vuln(VulnType.REFLECTED_XSS)
  public static class ReportingRule extends Rule {
    void run() {
      Exchange exchange =
          new Exchange(
              new Exchange.Request("GET", URI.create("https://app.test/"), Map.of(), null),
              new Exchange.Response(200, Map.of(), ""),
              Duration.ofMillis(1));
      report(new FindingLocation.Host("app.test"), exchange, "evidence", 0.9);
    }
  }
}
