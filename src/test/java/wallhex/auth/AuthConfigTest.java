package wallhex.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class AuthConfigTest {

  private static final Account ALICE = new Account("alice", "jim@juice-sh.op", "ncc-1701");
  private static final Account BOB = new Account("bob", "bender@juice-sh.op", "liquor");

  private static AuthConfig config(String loginUrl, String crawlAs, List<Account> accounts) {
    return new AuthConfig(
        loginUrl, "#logout", "#email", "#password", "#loginButton", crawlAs, accounts);
  }

  @Nested
  class Constructor {

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldRejectBlankLoginUrl(String loginUrl) {
      assertThatThrownBy(() -> config(loginUrl, "alice", List.of(ALICE)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("loginUrl");
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldRejectBlankLoggedInIndicator(String indicator) {
      assertThatThrownBy(
              () ->
                  new AuthConfig(
                      "http://app.test/login",
                      indicator,
                      "#email",
                      "#password",
                      "#loginButton",
                      "alice",
                      List.of(ALICE)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("loggedInIndicator");
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    void shouldRejectMissingAccounts(List<Account> accounts) {
      assertThatThrownBy(() -> config("http://app.test/login", "alice", accounts))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("accounts");
    }

    @Test
    void shouldRejectDuplicateIds() {
      Account otherAlice = new Account("alice", "other@juice-sh.op", "pass");

      assertThatThrownBy(() -> config("http://app.test/login", "alice", List.of(ALICE, otherAlice)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("duplicate account id: alice");
    }

    @Test
    void shouldRejectUnknownCrawlAs() {
      assertThatThrownBy(() -> config("http://app.test/login", "carol", List.of(ALICE, BOB)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("crawlAs names no account: carol");
    }
  }

  @Nested
  class CrawlAccount {

    @Test
    void shouldReturnAccountNamedByCrawlAs() {
      AuthConfig config = config("http://app.test/login", "bob", List.of(ALICE, BOB));

      assertThat(config.crawlAccount()).isEqualTo(BOB);
    }
  }

  @Nested
  class OtherAccount {

    @Test
    void shouldReturnFirstAccountOtherThanCrawlAs() {
      AuthConfig config = config("http://app.test/login", "bob", List.of(BOB, ALICE));

      assertThat(config.otherAccount()).contains(ALICE);
    }

    @Test
    void shouldBeEmptyWithSingleAccount() {
      AuthConfig config = config("http://app.test/login", "alice", List.of(ALICE));

      assertThat(config.otherAccount()).isEmpty();
    }
  }
}
