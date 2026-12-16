package wallhex.engine.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.auth.Session;
import wallhex.auth.SessionCookie;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.model.InsertionPoint;
import wallhex.engine.model.Location;

public class MutationTest {

  private static final InsertionPoint POINT =
      new InsertionPoint(
          new CapturedRequest("http://app.test/?id=1", "GET", null, "fetch"),
          Location.QUERY,
          "id",
          "1");

  @Nested
  class None {

    @Test
    void shouldChangeNothing() {
      assertThat(Mutation.none())
          .isEqualTo(new Mutation(Set.of(), Map.of(), null, null, null, false));
    }
  }

  @Nested
  class SetParam {

    @Test
    void shouldTargetPointWithValue() {
      Mutation mutation = Mutation.setParam(POINT, "2");

      assertThat(mutation.point()).isSameAs(POINT);
      assertThat(mutation.value()).isEqualTo("2");
    }

    @Test
    void shouldRejectPointWithoutValue() {
      assertThatThrownBy(() -> new Mutation(Set.of(), Map.of(), POINT, null, null, false))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  class AddHeader {

    @Test
    void shouldHoldOnlyTheHeader() {
      assertThat(Mutation.addHeader("X-A", "1"))
          .isEqualTo(new Mutation(Set.of(), Map.of("X-A", "1"), null, null, null, false));
    }
  }

  @Nested
  class Method {

    @Test
    void shouldHoldOnlyTheMethod() {
      assertThat(Mutation.method("PUT"))
          .isEqualTo(new Mutation(Set.of(), Map.of(), null, null, "PUT", false));
    }
  }

  @Nested
  class WithSession {

    @Test
    void shouldRemoveSessionHeadersAndAddNewOnes() {
      Session session =
          new Session(
              "{}", List.of(new SessionCookie("sid", "b", "app.test", "/")), Optional.empty());

      Mutation mutation = Mutation.withSession(session);

      assertThat(mutation.removedHeaders()).containsExactlyInAnyOrder("cookie", "authorization");
      assertThat(mutation.addedHeaders()).isEqualTo(Map.of("cookie", "sid=b"));
    }
  }

  @Nested
  class FollowingRedirects {

    @Test
    void shouldKeepRemovedHeaders() {
      Mutation mutation = Mutation.withSession(Session.anonymous()).followingRedirects();

      assertThat(mutation.removedHeaders()).containsExactlyInAnyOrder("cookie", "authorization");
    }

    @Test
    void shouldKeepOtherChanges() {
      Mutation mutation = Mutation.setParam(POINT, "2").followingRedirects();

      assertThat(mutation.followRedirects()).isTrue();
      assertThat(mutation.point()).isSameAs(POINT);
      assertThat(mutation.value()).isEqualTo("2");
    }
  }
}
