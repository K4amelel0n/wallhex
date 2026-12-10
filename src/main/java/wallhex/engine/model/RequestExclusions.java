package wallhex.engine.model;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import wallhex.crawler.capture.CapturedRequest;

public record RequestExclusions(List<String> pathKeywords, Set<String> methods) {

  public RequestExclusions {
    pathKeywords =
        List.copyOf(
            pathKeywords.stream().map(keyword -> keyword.toLowerCase(Locale.ROOT)).toList());
    methods =
        Set.copyOf(
            methods.stream()
                .map(method -> method.toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet()));
  }

  public boolean excludes(CapturedRequest request) {
    if (methods.contains(request.method().toUpperCase(Locale.ROOT))) {
      return true;
    }
    String path = RequestUrl.parse(request.url()).path().toLowerCase(Locale.ROOT);
    return pathKeywords.stream().anyMatch(path::contains);
  }
}
