package wallhex.crawler.worker;

import wallhex.crawler.event.CrawlListener;
import wallhex.crawler.graph.ReplayPath;
import wallhex.crawler.model.BrowserObservation;
import wallhex.crawler.model.CrawlTask;

public interface TaskExecutor extends AutoCloseable {

  BrowserObservation open(String url, CrawlListener listener);

  void execute(CrawlTask task, ReplayPath path, CrawlListener listener);

  @Override
  void close();
}
