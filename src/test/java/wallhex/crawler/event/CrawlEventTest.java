package wallhex.crawler.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import wallhex.crawler.browser.ElementTarget;
import wallhex.crawler.capture.CapturedRequest;
import wallhex.crawler.result.ErrorKind;
import wallhex.crawler.result.ExecutionError;
import wallhex.crawler.task.ClickTask;
import wallhex.crawler.task.CrawlTask;

class CrawlEventTest {

  private static final ElementTarget TARGET = new ElementTarget("#buy", "buy", "Buy");
  private static final CrawlTask TASK = new ClickTask("https://example.com/home", TARGET, 1);
  private static final CapturedRequest REQUEST =
      new CapturedRequest("https://example.com/api", "GET", null, "xhr");
  private static final ExecutionError ERROR =
      new ExecutionError(TASK, ErrorKind.CLICK_TIMEOUT, "timed out");

  @Nested
  class PageObserved {

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\n"})
    void shouldRejectBlankUrl(String url) {
      assertThrows(
          IllegalArgumentException.class, () -> new CrawlEvent.PageObserved(url, List.of(TARGET)));
    }

    @Test
    void shouldRejectNullCandidates() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlEvent.PageObserved("https://example.com", null));
    }

    @Test
    void shouldCopyCandidatesDefensively() {
      List<ElementTarget> source = new ArrayList<>(List.of(TARGET));
      var event = new CrawlEvent.PageObserved("https://example.com", source);
      source.clear();
      assertEquals(List.of(TARGET), event.candidates());
    }
  }

  @Nested
  class ComponentsRevealed {

    @Test
    void shouldRejectNullTask() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlEvent.ComponentsRevealed(null, "https://example.com", List.of()));
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\n"})
    void shouldRejectBlankPageUrl(String pageUrl) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlEvent.ComponentsRevealed(TASK, pageUrl, List.of()));
    }

    @Test
    void shouldRejectNullRevealed() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlEvent.ComponentsRevealed(TASK, "https://example.com", null));
    }

    @Test
    void shouldCopyRevealedDefensively() {
      List<ElementTarget> source = new ArrayList<>(List.of(TARGET));
      var event = new CrawlEvent.ComponentsRevealed(TASK, "https://example.com", source);
      source.clear();
      assertEquals(List.of(TARGET), event.revealed());
    }
  }

  @Nested
  class NavigationOccurred {

    @Test
    void shouldRejectNullTask() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlEvent.NavigationOccurred(null, "https://a.com", "https://b.com"));
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\n"})
    void shouldRejectBlankFromUrl(String fromUrl) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlEvent.NavigationOccurred(TASK, fromUrl, "https://b.com"));
    }

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\n"})
    void shouldRejectBlankToUrl(String toUrl) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlEvent.NavigationOccurred(TASK, "https://a.com", toUrl));
    }
  }

  @Nested
  class RequestsCaptured {

    @Test
    void shouldRejectNullTask() {
      assertThrows(
          IllegalArgumentException.class, () -> new CrawlEvent.RequestsCaptured(null, List.of()));
    }

    @Test
    void shouldRejectNullRequests() {
      assertThrows(
          IllegalArgumentException.class, () -> new CrawlEvent.RequestsCaptured(TASK, null));
    }

    @Test
    void shouldCopyRequestsDefensively() {
      List<CapturedRequest> source = new ArrayList<>(List.of(REQUEST));
      var event = new CrawlEvent.RequestsCaptured(TASK, source);
      source.clear();
      assertEquals(List.of(REQUEST), event.requests());
    }
  }

  @Nested
  class PageRequestsCaptured {

    @ParameterizedTest(name = "[{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void shouldRejectBlankPageUrl(String pageUrl) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlEvent.PageRequestsCaptured(pageUrl, List.of()));
    }

    @Test
    void shouldRejectNullRequests() {
      assertThrows(
          IllegalArgumentException.class,
          () -> new CrawlEvent.PageRequestsCaptured("https://example.com", null));
    }

    @Test
    void shouldCopyRequestsDefensively() {
      List<CapturedRequest> source = new ArrayList<>(List.of(REQUEST));
      var event = new CrawlEvent.PageRequestsCaptured("https://example.com", source);
      source.clear();
      assertEquals(List.of(REQUEST), event.requests());
    }
  }

  @Nested
  class TaskFinished {

    @Test
    void shouldRejectNullTask() {
      assertThrows(IllegalArgumentException.class, () -> new CrawlEvent.TaskFinished(null, true));
    }
  }

  @Nested
  class TaskFailed {

    @Test
    void shouldRejectNullTask() {
      assertThrows(IllegalArgumentException.class, () -> new CrawlEvent.TaskFailed(null, ERROR));
    }

    @Test
    void shouldRejectNullError() {
      assertThrows(IllegalArgumentException.class, () -> new CrawlEvent.TaskFailed(TASK, null));
    }
  }

  @Nested
  class Listener {

    @Test
    void shouldReceiveEmittedEvents() {
      List<CrawlEvent> received = new ArrayList<>();
      CrawlListener listener = received::add;
      var event = new CrawlEvent.TaskFinished(TASK, false);

      listener.onEvent(event);

      assertEquals(List.of(event), received);
    }
  }

  @Nested
  class Switch {

    private String describe(CrawlEvent event) {
      return switch (event) {
        case CrawlEvent.PageObserved e -> "page";
        case CrawlEvent.ComponentsRevealed e -> "components";
        case CrawlEvent.NavigationOccurred e -> "navigation";
        case CrawlEvent.RequestsCaptured e -> "requests";
        case CrawlEvent.PageRequestsCaptured e -> "page requests";
        case CrawlEvent.FormsDiscovered e -> "forms";
        case CrawlEvent.PageFormsDiscovered e -> "page forms";
        case CrawlEvent.TaskFinished e -> "finished";
        case CrawlEvent.TaskFailed e -> "failed";
      };
    }

    @Test
    void shouldBeExhaustiveOverSealedInterface() {
      assertEquals("finished", describe(new CrawlEvent.TaskFinished(TASK, true)));
      assertEquals(
          "page requests",
          describe(new CrawlEvent.PageRequestsCaptured("https://example.com", List.of())));
      assertEquals("failed", describe(new CrawlEvent.TaskFailed(TASK, ERROR)));
    }
  }
}
