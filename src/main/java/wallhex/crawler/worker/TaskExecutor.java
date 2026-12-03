package wallhex.crawler.worker;

import wallhex.crawler.graph.ReplayPlan;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ExecutionResult;

public interface TaskExecutor extends AutoCloseable {

  BrowserObservation open(String url);

  ExecutionResult execute(CrawlTask task, ReplayPlan plan);

  @Override
  void close();
}
