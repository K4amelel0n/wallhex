package wallhex;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import wallhex.config.ConfigFile;
import wallhex.config.WallhexConfig;
import wallhex.engine.rules.Idor;

class AppTest {

  private static final String TARGET = "target:\n  url: http://127.0.0.1:1\n";
  private static final String AUTH =
      """
      auth:
        loginUrl: http://127.0.0.1:1/login
        loggedInIndicator: "#logout"
        crawlAs: alice
        accounts:
          - id: alice
            username: alice
            password: secret
      """;
  private static final String SECOND_ACCOUNT =
      """
          - id: bob
            username: bob
            password: secret
      """;

  @TempDir private Path dir;

  private WallhexConfig config(String yaml) throws IOException {
    return ConfigFile.load(Files.writeString(dir.resolve("wallhex.yaml"), yaml));
  }

  @Nested
  class Rules {

    @Test
    void shouldLeaveOutIdorWithoutAuth() throws IOException {
      assertThat(App.rules(config(TARGET))).isNotEmpty().doesNotHaveAnyElementsOfTypes(Idor.class);
    }

    @Test
    void shouldLeaveOutIdorWithSingleAccount() throws IOException {
      assertThat(App.rules(config(TARGET + AUTH)))
          .isNotEmpty()
          .doesNotHaveAnyElementsOfTypes(Idor.class);
    }

    @Test
    void shouldLeaveOutIdorWhenSecondLoginFails() throws IOException {
      assertThat(App.rules(config(TARGET + AUTH + SECOND_ACCOUNT)))
          .isNotEmpty()
          .doesNotHaveAnyElementsOfTypes(Idor.class);
    }
  }
}
