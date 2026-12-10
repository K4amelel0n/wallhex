package wallhex.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.engine.http.Exchange;
import wallhex.engine.http.Http;
import wallhex.engine.http.Mutation;
import wallhex.engine.http.RequestBudgetExceededException;
import wallhex.engine.model.Representatives;
import wallhex.engine.model.RequestExclusions;
import wallhex.engine.model.Sample;

public class BaselinesTest {

  private static final RequestExclusions NO_EXCLUSIONS = new RequestExclusions(List.of(), Set.of());

  private final Http http = mock(Http.class);

  @Nested
  class Collect {

    @Test
    void shouldSendEachRequestOnce() throws Exception {
      CapturedRequest first = request("GET", "http://app.test/p/1?id=1");
      when(http.send(any(CapturedRequest.class), any(Mutation.class))).thenReturn(exchange("a"));

      Baselines.collect(Representatives.from(List.of(first), NO_EXCLUSIONS), http);

      verify(http, times(1)).send(first, Mutation.none());
    }

    @Test
    void shouldSendPointRequestThatDiffersFromEndpointRepresentative() throws Exception {
      CapturedRequest first = request("GET", "http://app.test/p/1");
      CapturedRequest second = request("GET", "http://app.test/p/2?id=5");
      when(http.send(any(CapturedRequest.class), any(Mutation.class))).thenReturn(exchange("a"));

      Baselines.collect(Representatives.from(List.of(first, second), NO_EXCLUSIONS), http);

      verify(http, times(1)).send(first, Mutation.none());
      verify(http, times(1)).send(second, Mutation.none());
    }

    @Test
    void shouldSkipRequestWhoseBaselineFailed() throws Exception {
      CapturedRequest first = request("GET", "http://app.test/p/1");
      CapturedRequest other = request("GET", "http://app.test/q");
      when(http.send(eq(first), any(Mutation.class))).thenThrow(new IOException("refused"));
      when(http.send(eq(other), any(Mutation.class))).thenReturn(exchange("b"));

      Baselines baselines =
          Baselines.collect(Representatives.from(List.of(first, other), NO_EXCLUSIONS), http);

      assertThat(baselines.sampleFor(first)).isEmpty();
      assertThat(baselines.sampleFor(other)).isPresent();
    }

    @Test
    void shouldNotSwallowExhaustedBudget() throws Exception {
      CapturedRequest first = request("GET", "http://app.test/p/1");
      when(http.send(any(CapturedRequest.class), any(Mutation.class)))
          .thenThrow(new RequestBudgetExceededException(1));

      assertThatThrownBy(
              () -> Baselines.collect(Representatives.from(List.of(first), NO_EXCLUSIONS), http))
          .isInstanceOf(RequestBudgetExceededException.class);
    }
  }

  @Nested
  class SampleFor {

    @Test
    void shouldPairRequestWithItsBaseline() throws Exception {
      CapturedRequest first = request("GET", "http://app.test/p/1");
      Exchange baseline = exchange("a");
      when(http.send(eq(first), any(Mutation.class))).thenReturn(baseline);

      Baselines baselines =
          Baselines.collect(Representatives.from(List.of(first), NO_EXCLUSIONS), http);

      assertThat(baselines.sampleFor(first)).contains(new Sample(first, baseline));
    }

    @Test
    void shouldBeEmptyForUnknownRequest() throws Exception {
      Baselines baselines = Baselines.collect(Representatives.from(List.of(), NO_EXCLUSIONS), http);

      assertThat(baselines.sampleFor(request("GET", "http://app.test/x"))).isEmpty();
    }
  }

  @Nested
  class Samples {

    @Test
    void shouldListOnlyEndpointRepresentatives() throws Exception {
      CapturedRequest first = request("GET", "http://app.test/p/1");
      CapturedRequest second = request("GET", "http://app.test/p/2?id=5");
      when(http.send(any(CapturedRequest.class), any(Mutation.class))).thenReturn(exchange("a"));

      Baselines baselines =
          Baselines.collect(Representatives.from(List.of(first, second), NO_EXCLUSIONS), http);

      assertThat(baselines.samples()).extracting(Sample::request).containsExactly(first);
      assertThat(baselines.sampleFor(second)).isPresent();
    }

    @Test
    void shouldSkipEndpointWhoseBaselineFailed() throws Exception {
      CapturedRequest first = request("GET", "http://app.test/p/1");
      CapturedRequest other = request("GET", "http://app.test/q");
      when(http.send(eq(first), any(Mutation.class))).thenThrow(new IOException("refused"));
      when(http.send(eq(other), any(Mutation.class))).thenReturn(exchange("b"));

      Baselines baselines =
          Baselines.collect(Representatives.from(List.of(first, other), NO_EXCLUSIONS), http);

      assertThat(baselines.samples()).extracting(Sample::request).containsExactly(other);
    }

    @Test
    void shouldBeEmptyWithoutRequests() throws Exception {
      Baselines baselines = Baselines.collect(Representatives.from(List.of(), NO_EXCLUSIONS), http);

      assertThat(baselines.samples()).isEmpty();
    }
  }

  private static CapturedRequest request(String method, String url) {
    return new CapturedRequest(url, method, null, "fetch");
  }

  private static Exchange exchange(String body) {
    return new Exchange(
        new Exchange.Request("GET", URI.create("http://app.test/"), Map.of(), null),
        new Exchange.Response(200, Map.of(), body),
        Duration.ZERO);
  }
}
