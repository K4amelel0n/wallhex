package wallhex.evaluation;

import java.util.Locale;
import java.util.Set;

public final class StaticResource {

  private static final Set<String> EXTENSIONS =
      Set.of(
          "js", "mjs", "css", "map", "png", "jpg", "jpeg", "gif", "svg", "ico", "webp", "avif",
          "woff", "woff2", "ttf", "eot");

  private StaticResource() {}

  public static boolean isStatic(String path) {
    if (path == null) {
      return false;
    }
    int lastSlash = path.lastIndexOf('/');
    int dot = path.lastIndexOf('.');
    if (dot <= lastSlash) {
      return false;
    }
    return EXTENSIONS.contains(path.substring(dot + 1).toLowerCase(Locale.ROOT));
  }
}
