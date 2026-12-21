package wallhex.report;

import com.samskivert.mustache.Mustache;
import com.samskivert.mustache.Template;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

final class Templates {

  private Templates() {}

  static Template html(String name) {
    return compiler().escapeHTML(true).compile(read(name));
  }

  static Template text(String name) {
    return compiler().escapeHTML(false).compile(read(name));
  }

  private static Mustache.Compiler compiler() {
    return Mustache.compiler().nullValue("").emptyStringIsFalse(true).zeroIsFalse(true);
  }

  private static String read(String name) {
    try (InputStream in = Templates.class.getResourceAsStream(name)) {
      if (in == null) {
        throw new IllegalStateException("report template not found: " + name);
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
