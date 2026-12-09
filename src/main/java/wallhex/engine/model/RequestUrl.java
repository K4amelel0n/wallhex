package wallhex.engine.model;

record RequestUrl(String path, String query) {

  static RequestUrl parse(String url) {
    String withoutFragment = url;
    int hash = withoutFragment.indexOf('#');
    if (hash >= 0) {
      withoutFragment = withoutFragment.substring(0, hash);
    }
    int queryStart = withoutFragment.indexOf('?');
    String beforeQuery =
        queryStart < 0 ? withoutFragment : withoutFragment.substring(0, queryStart);
    String query = queryStart < 0 ? "" : withoutFragment.substring(queryStart + 1);
    return new RequestUrl(pathOf(beforeQuery), query);
  }

  private static String pathOf(String urlWithoutQuery) {
    int scheme = urlWithoutQuery.indexOf("://");
    if (scheme < 0) {
      return urlWithoutQuery;
    }
    int pathStart = urlWithoutQuery.indexOf('/', scheme + 3);
    return pathStart < 0 ? "/" : urlWithoutQuery.substring(pathStart);
  }
}
