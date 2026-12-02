package wallhex.crawler.worker;

import wallhex.crawler.graph.ReplayPlan;
import wallhex.crawler.model.CrawlTask;
import wallhex.crawler.model.ExecutionResult;

public interface TaskExecutor {

  ExecutionResult execute(CrawlTask task, ReplayPlan plan);
}
