/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Records which client instance sent each request.
 *
 * <p>Clients send an {@value #HEADER} header with a stable ID for their instance (for example,
 * {@code storefront-7f3c9a2e} or {@code gate-scanner-dev-1}). The filter puts the ID in the
 * logging context, so every log line written while handling the request includes it, echoes it in
 * the response, and logs one access line per request. Requests without the header are logged as
 * {@value #ANONYMOUS}; invalid values are logged as {@value #INVALID}. The header is for tracing
 * only: ownership is still enforced with customer IDs, and scans are attributed to their
 * {@code scannerId}.
 */
@Component
public class ClientIdentificationFilter extends OncePerRequestFilter {

  /** Request and response header that carries the client instance ID. */
  public static final String HEADER = "X-Client-Id";

  /** Logging context key for the client instance ID. */
  public static final String MDC_KEY = "clientId";

  /** ID logged when a request has no client header. */
  public static final String ANONYMOUS = "anonymous";

  /** ID logged when the client header has an invalid value. */
  public static final String INVALID = "invalid";

  private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9._:-]{1,64}");
  private static final Logger LOG = LoggerFactory.getLogger(ClientIdentificationFilter.class);

  /**
   * Returns the client instance ID to record for a header value.
   *
   * @param headerValue value of the {@value #HEADER} header, or {@code null}
   * @return the trimmed ID, {@value #ANONYMOUS}, or {@value #INVALID}
   */
  public static String resolveClientId(String headerValue) {
    if (headerValue == null || headerValue.isBlank()) {
      return ANONYMOUS;
    }
    String trimmed = headerValue.trim();
    return VALID_ID.matcher(trimmed).matches() ? trimmed : INVALID;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String clientId = resolveClientId(request.getHeader(HEADER));
    long started = System.nanoTime();
    MDC.put(MDC_KEY, clientId);
    response.setHeader(HEADER, clientId);
    try {
      filterChain.doFilter(request, response);
    } finally {
      long elapsedMillis = (System.nanoTime() - started) / 1_000_000;
      if (LOG.isInfoEnabled()) {
        LOG.info(
            "client={} {} {} status={} {}ms",
            clientId,
            request.getMethod(),
            request.getRequestURI(),
            response.getStatus(),
            elapsedMillis);
      }
      MDC.remove(MDC_KEY);
    }
  }
}
