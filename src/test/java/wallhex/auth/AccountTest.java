package wallhex.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class AccountTest {

  @Nested
  class Constructor {

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldRejectBlankId(String id) {
      assertThatThrownBy(() -> new Account(id, "jim", "secret"))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("id");
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldRejectBlankUsername(String username) {
      assertThatThrownBy(() -> new Account("alice", username, "secret"))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("username");
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    void shouldRejectEmptyPassword(String password) {
      assertThatThrownBy(() -> new Account("alice", "jim", password))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("password");
    }
  }

  @Nested
  class ToString {

    @Test
    void shouldNotRevealPassword() {
      Account account = new Account("alice", "jim@juice-sh.op", "ncc-1701");

      assertThat(account.toString())
          .contains("alice", "jim@juice-sh.op")
          .doesNotContain("ncc-1701");
    }
  }
}
