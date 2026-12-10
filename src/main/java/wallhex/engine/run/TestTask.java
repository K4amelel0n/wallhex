package wallhex.engine.run;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import wallhex.engine.rule.Handler;

public record TestTask(Handler handler, List<Object> arguments) {

  private static final Logger log = LoggerFactory.getLogger(TestTask.class);

  public TestTask {
    Objects.requireNonNull(handler, "handler");
    arguments = List.copyOf(arguments);
  }

  public boolean run() {
    try {
      handler.method().invoke(handler.rule(), arguments.toArray());
      return true;
    } catch (InvocationTargetException e) {
      Throwable cause = e.getCause();
      if (cause instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      log.warn("Task {} failed: {}", name(), cause.toString());
      return false;
    } catch (IllegalAccessException e) {
      log.warn("Task {} cannot be invoked: {}", name(), e.toString());
      return false;
    }
  }

  private String name() {
    return handler.rule().getClass().getSimpleName() + "." + handler.method().getName();
  }
}
