package wallhex.engine.run;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.http.Exchange;
import wallhex.engine.model.Sample;
import wallhex.engine.rule.Handler;
import wallhex.engine.rule.Passive;
import wallhex.engine.rule.Rule;
import wallhex.engine.rule.RuleRegistryTest;

public class TestTaskTest {

  private final Sample sample = sample();

  @Nested
  class Run {

    @Test
    void shouldCallRuleMethodWithArguments() {
      RecordingRule rule = new RecordingRule();
      TestTask task = new TestTask(handlerOf(rule, "check"), List.of(sample));

      boolean succeeded = task.run();

      assertThat(succeeded).isTrue();
      assertThat(rule.received).containsExactly(sample);
    }

    @Test
    void shouldCallPublicRuleFromAnotherPackage() {
      RuleRegistryTest.ValidRule rule = new RuleRegistryTest.ValidRule();
      TestTask task = new TestTask(handlerOf(rule, "passiveCheck"), List.of(sample));

      assertThat(task.run()).isTrue();
    }

    @Test
    void shouldReportFailureWhenRuleThrows() {
      TestTask task = new TestTask(handlerOf(new ThrowingRule(), "check"), List.of(sample));

      assertThat(task.run()).isFalse();
    }

    @Test
    void shouldRestoreInterruptWhenRuleIsInterrupted() {
      TestTask task = new TestTask(handlerOf(new InterruptedRule(), "check"), List.of(sample));

      boolean succeeded = task.run();

      boolean interrupted = Thread.interrupted();
      assertThat(succeeded).isFalse();
      assertThat(interrupted).isTrue();
    }
  }

  public static class RecordingRule extends Rule {

    final List<Sample> received = new ArrayList<>();

    @Passive
    public void check(Sample sample) {
      received.add(sample);
    }
  }

  public static class ThrowingRule extends Rule {

    @Passive
    public void check(Sample sample) {
      throw new IllegalStateException("boom");
    }
  }

  public static class InterruptedRule extends Rule {

    @Passive
    public void check(Sample sample) throws InterruptedException {
      throw new InterruptedException();
    }
  }

  private static Handler handlerOf(Rule rule, String methodName) {
    Method method =
        Arrays.stream(rule.getClass().getMethods())
            .filter(candidate -> candidate.getName().equals(methodName))
            .findFirst()
            .orElseThrow();
    Annotation annotation = method.getAnnotations()[0];
    return new Handler(rule, method, annotation);
  }

  private static Sample sample() {
    CapturedRequest request = new CapturedRequest("http://app.test/", "GET", null, "fetch");
    Exchange baseline =
        new Exchange(
            new Exchange.Request("GET", URI.create("http://app.test/"), Map.of(), null),
            new Exchange.Response(200, Map.of(), "ok"),
            Duration.ZERO);
    return new Sample(request, baseline);
  }
}
