package wallhex.engine.http;

public final class RequestBudgetExceededException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public RequestBudgetExceededException(long limit) {
    super("request budget exhausted: limit of " + limit + " requests reached");
  }
}
