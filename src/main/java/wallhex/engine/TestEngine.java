package wallhex.engine;

import java.lang.annotation.Annotation;
import java.util.Arrays;
import java.util.List;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.http.Http;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Representatives;
import wallhex.engine.model.RequestExclusions;
import wallhex.engine.rule.Handler;
import wallhex.engine.rule.Param;
import wallhex.engine.rule.Passive;
import wallhex.engine.rule.Request;
import wallhex.engine.rule.RuleRegistry;
import wallhex.engine.run.TestTask;

public class TestEngine {

  private static final List<Class<? extends Annotation>> PHASES =
      List.of(Passive.class, Request.class, Param.class);

  private final RuleRegistry ruleRegistry;
  private final RequestExclusions requestExclusions;
  private final Http http;

  public TestEngine(RuleRegistry ruleRegistry, RequestExclusions requestExclusions, Http http) {
    this.ruleRegistry = ruleRegistry;
    this.requestExclusions = requestExclusions;
    this.http = http;
  }

  public int run(List<CapturedRequest> testable) throws InterruptedException {
    Representatives representatives = Representatives.from(testable, requestExclusions);
    Baselines baselines = Baselines.collect(representatives, http);

    int failed = 0;
    for (Class<? extends Annotation> phase : PHASES) {
      List<TestTask> tasks =
          ruleRegistry.handlersFor(phase).stream()
              .flatMap(handler -> tasksFor(handler, representatives, baselines).stream())
              .toList();
      failed += runAll(tasks);
    }
    return failed;
  }

  private List<TestTask> tasksFor(
      Handler handler, Representatives representatives, Baselines baselines) {
    if (handler.annotation() instanceof Param param) {
      return paramTasks(handler, param, representatives, baselines);
    }
    return sampleTasks(handler, baselines);
  }

  private List<TestTask> sampleTasks(Handler handler, Baselines baselines) {
    return baselines.samples().stream()
        .map(sample -> new TestTask(handler, List.of(sample)))
        .toList();
  }

  private List<TestTask> paramTasks(
      Handler handler, Param param, Representatives representatives, Baselines baselines) {
    return representatives.insertionPoints().stream()
        .filter(point -> matches(param, point))
        .flatMap(
            point ->
                baselines
                    .sampleFor(point.request())
                    .map(sample -> new TestTask(handler, List.of(sample, point)))
                    .stream())
        .toList();
  }

  private boolean matches(Param param, InsertionPoint point) {
    return param.names().length == 0 || Arrays.asList(param.names()).contains(point.name());
  }

  private int runAll(List<TestTask> tasks) {
    int failed = 0;
    for (TestTask task : tasks) {
      if (!task.run()) {
        failed++;
      }
    }
    return failed;
  }
}
