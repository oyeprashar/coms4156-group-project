/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.servlet.ServletException;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Unit and class tests for {@link ClientIdentificationFilter}, using Spring's servlet test
 * doubles. Partition IDs (U-CLIENT-*) refer to docs/TESTING.md.
 */
class ClientIdentificationFilterTest {

  private ClientIdentificationFilter filter;
  private MockHttpServletRequest request;
  private MockHttpServletResponse response;

  @BeforeEach
  void setUp() {
    filter = new ClientIdentificationFilter();
    request = new MockHttpServletRequest("POST", "/v1/validate-ticket");
    response = new MockHttpServletResponse();
  }

  @AfterEach
  void clearMdc() {
    MDC.clear();
  }

  // U-CLIENT-1: header missing (null, empty, blank) -> anonymous.
  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   "})
  void missingHeaderIsAnonymous(String header) {
    assertEquals("anonymous", ClientIdentificationFilter.resolveClientId(header));
  }

  // U-CLIENT-2: valid IDs, including 1 and 64 characters and padded values.
  @ParameterizedTest
  @CsvSource({
    "storefront-7f3c9a2e, storefront-7f3c9a2e",
    "a, a",
    "'  gate-scanner:dev_1.2  ', gate-scanner:dev_1.2"
  })
  void validHeaderIsUsed(String header, String expected) {
    assertEquals(expected, ClientIdentificationFilter.resolveClientId(header));
  }

  @Test
  void sixtyFourCharacterIdIsValidAndSixtyFiveIsNot() {
    assertEquals("a".repeat(64), ClientIdentificationFilter.resolveClientId("a".repeat(64)));
    assertEquals("invalid", ClientIdentificationFilter.resolveClientId("a".repeat(65)));
  }

  // U-CLIENT-3: invalid characters -> invalid (never echoed back or logged verbatim).
  @ParameterizedTest
  @ValueSource(strings = {"has space", "new\nline", "<script>", "emoji-🎫"})
  void invalidHeaderIsReplaced(String header) {
    assertEquals("invalid", ClientIdentificationFilter.resolveClientId(header));
  }

  // Class test: the ID is in the logging context during the request and removed afterwards.
  @Test
  void putsClientIdInContextDuringRequestAndEchoesIt() throws ServletException, IOException {
    request.addHeader(ClientIdentificationFilter.HEADER, "gate-scanner-dev-1");
    AtomicReference<String> seenByHandler = new AtomicReference<>();

    filter.doFilter(
        request,
        response,
        new MockFilterChain() {
          @Override
          public void doFilter(
              jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
            seenByHandler.set(MDC.get(ClientIdentificationFilter.MDC_KEY));
          }
        });

    assertEquals("gate-scanner-dev-1", seenByHandler.get());
    assertEquals("gate-scanner-dev-1", response.getHeader(ClientIdentificationFilter.HEADER));
    assertNull(MDC.get(ClientIdentificationFilter.MDC_KEY));
  }

  // Class test: the logging context is cleared even when the handler throws.
  @Test
  void clearsContextWhenHandlerFails() {
    assertThrows(
        IllegalStateException.class,
        () ->
            filter.doFilter(
                request,
                response,
                new MockFilterChain() {
                  @Override
                  public void doFilter(
                      jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                    throw new IllegalStateException("boom");
                  }
                }));

    assertEquals("anonymous", response.getHeader(ClientIdentificationFilter.HEADER));
    assertNull(MDC.get(ClientIdentificationFilter.MDC_KEY));
  }
}
