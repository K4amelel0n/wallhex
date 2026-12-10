package wallhex.crawler.capture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

public class CapturedResponseTest {

  @Nested
  class ContentType {

    @Test
    void shouldReadContentTypeHeader() {
      CapturedResponse response =
          new CapturedResponse(200, Map.of("content-type", "text/html"), 10, 5);

      assertEquals("text/html", response.contentType());
    }

    @Test
    void shouldBeNullWhenHeaderMissing() {
      CapturedResponse response = new CapturedResponse(204, Map.of(), 0, 5);

      assertNull(response.contentType());
    }
  }

  @Nested
  class Constructor {

    @Test
    void shouldTreatNullHeadersAsEmpty() {
      CapturedResponse response = new CapturedResponse(200, null, 0, 5);

      assertEquals(Map.of(), response.headers());
    }
  }
}
