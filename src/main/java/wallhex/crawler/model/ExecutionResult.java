package wallhex.crawler.model;

public sealed interface ExecutionResult {

  record Success(
      BrowserObservation observation, ActionResult actionResult, boolean reachedWithoutReload)
      implements ExecutionResult {

    public Success {
      if (observation == null) {
        throw new IllegalArgumentException("observation must not be null");
      }
      if (actionResult == null) {
        throw new IllegalArgumentException("actionResult must not be null");
      }
    }
  }

  record Failure(ExecutionError error) implements ExecutionResult {

    public Failure {
      if (error == null) {
        throw new IllegalArgumentException("error must not be null");
      }
    }
  }
}
