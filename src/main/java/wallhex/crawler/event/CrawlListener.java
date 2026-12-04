package wallhex.crawler.event;

@FunctionalInterface
public interface CrawlListener {

  void onEvent(CrawlEvent event);
}
