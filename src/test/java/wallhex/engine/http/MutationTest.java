package wallhex.engine.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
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
      assertThat(Mutation.none()).isEqualTo(new Mutation(Map.of(), null, null, null, false));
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
      assertThatThrownBy(() -> new Mutation(Map.of(), POINT, null, null, false))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  class AddHeader {

    @Test
    void shouldHoldOnlyTheHeader() {
      assertThat(Mutation.addHeader("X-A", "1"))
          .isEqualTo(new Mutation(Map.of("X-A", "1"), null, null, null, false));
    }
  }

  @Nested
  class Method {

    @Test
    void shouldHoldOnlyTheMethod() {
      assertThat(Mutation.method("PUT"))
          .isEqualTo(new Mutation(Map.of(), null, null, "PUT", false));
    }
  }

  @Nested
  class FollowingRedirects {

    @Test
    void shouldKeepOtherChanges() {
      Mutation mutation = Mutation.setParam(POINT, "2").followingRedirects();

      assertThat(mutation.followRedirects()).isTrue();
      assertThat(mutation.point()).isSameAs(POINT);
      assertThat(mutation.value()).isEqualTo("2");
    }
  }
}
