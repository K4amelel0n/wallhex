package wallhex.crawler.task;

public sealed interface CrawlTask permits ClickTask, SubmitTask {

  String pageUrl();

  int depth();

  TaskKey key();
}
