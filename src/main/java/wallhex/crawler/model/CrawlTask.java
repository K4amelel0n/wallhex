package wallhex.crawler.model;

public sealed interface CrawlTask permits ClickTask, SubmitTask {

  String pageUrl();

  int depth();

  TaskKey key();
}
