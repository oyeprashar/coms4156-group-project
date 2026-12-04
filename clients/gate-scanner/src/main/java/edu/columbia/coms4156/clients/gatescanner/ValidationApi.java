/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.TreeMap;

/**
 * The gate scanner's HTTP client. It uses only {@code POST /v1/validate-ticket} and {@code GET
 * /v1/scanners/{scannerId}/scans}, and reads only documented fields.
 *
 * <p>Network errors and 5xx responses are retried with the same scan ID, which the service
 * treats as the same scan, so a retry after a lost response cannot turn a successful entry into
 * ALREADY_USED.
 */
public class ValidationApi {

  private final HttpClient http;
  private final ObjectMapper json = new ObjectMapper();
  private final String baseUrl;
  private final String clientId;
  private final int attempts;
  private final long backoffMillis;

  /**
   * Creates the client.
   *
   * @param baseUrl service URL
   * @param clientId value for the {@code X-Client-Id} header (the scanner ID)
   * @param attempts tries per request, at least 1
   * @param backoffMillis wait before the first retry; doubled for each later retry
   */
  public ValidationApi(String baseUrl, String clientId, int attempts, long backoffMillis) {
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    this.clientId = clientId;
    this.attempts = Math.max(1, attempts);
    this.backoffMillis = backoffMillis;
    this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
  }

  /**
   * Validates one scan.
   *
   * @param scan what was scanned and where
   * @return the service's result
   * @throws ServiceUnavailableException if every attempt failed to get an answer
   * @throws RejectedRequestException if the service rejected the request (4xx)
   */
  public ScanResult validate(Scan scan) {
    ObjectNode body = json.createObjectNode();
    body.put("ticketId", scan.ticketId());
    body.put("eventId", scan.eventId());
    body.put("scannerId", scan.scannerId());
    body.put("scanId", scan.scanId());
    body.put("mode", scan.mode());
    body.put("clientTimestamp", OffsetDateTime.now(ZoneOffset.UTC).toString());
    if (scan.gateId() != null) {
      body.put("gateId", scan.gateId());
    }
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(baseUrl + "/v1/validate-ticket"))
            .timeout(Duration.ofSeconds(5))
            .header("X-Client-Id", clientId)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();
    JsonNode response = sendWithRetry(request);
    String result = response.path("result").asText();
    String time =
        response.hasNonNull("serverRedemptionTime")
            ? response.path("serverRedemptionTime").asText()
            : response.path("firstRedemptionTime").asText(null);
    return new ScanResult(
        result,
        response.path("ticketId").asText(scan.ticketId()),
        response.path("scanId").asText(scan.scanId()),
        response.path("gate").asText(null),
        time,
        response.path("replayed").asBoolean(false));
  }

  /**
   * Reads the service's record of this scanner's scans, as result counts.
   *
   * @param scannerId scanner instance ID
   * @param eventId event filter
   * @return result code to count
   */
  public Map<String, Long> serverCounts(String scannerId, String eventId) {
    String path =
        "/v1/scanners/" + URLEncoder.encode(scannerId, StandardCharsets.UTF_8) + "/scans?eventId="
            + URLEncoder.encode(eventId, StandardCharsets.UTF_8) + "&limit=1";
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(baseUrl + path))
            .timeout(Duration.ofSeconds(10))
            .header("X-Client-Id", clientId)
            .GET()
            .build();
    JsonNode response = sendWithRetry(request);
    Map<String, Long> counts = new TreeMap<>();
    response.path("resultCounts").fields()
        .forEachRemaining(entry -> counts.put(entry.getKey(), entry.getValue().asLong()));
    return counts;
  }

  private JsonNode sendWithRetry(HttpRequest request) {
    String lastProblem = "no attempt made";
    for (int attempt = 1; attempt <= attempts; attempt++) {
      try {
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        JsonNode body = parse(response.body());
        int status = response.statusCode();
        if (status < 300) {
          return body;
        }
        String error = body.path("error").asText("HTTP_" + status);
        if (status < 500) {
          throw new RejectedRequestException(status, error + ": " + body.path("message").asText());
        }
        lastProblem = "HTTP " + status + " " + error;
      } catch (IOException exception) {
        lastProblem = exception.toString();
      } catch (InterruptedException exception) {
        Thread.currentThread().interrupt();
        throw new ServiceUnavailableException("Interrupted");
      }
      if (attempt < attempts) {
        sleep(backoffMillis << (attempt - 1));
      }
    }
    throw new ServiceUnavailableException(
        "No answer from " + baseUrl + " after " + attempts + " attempt(s): " + lastProblem);
  }

  private JsonNode parse(String text) {
    try {
      return text == null || text.isBlank() ? json.createObjectNode() : json.readTree(text);
    } catch (IOException exception) {
      return json.createObjectNode();
    }
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
    }
  }

  /**
   * One scan to validate.
   *
   * @param ticketId scanned ticket ID
   * @param eventId event this gate is admitting
   * @param scannerId this scanner's ID
   * @param scanId unique ID for this scan; reused only for retries
   * @param mode REDEEM or VERIFY
   * @param gateId this scanner's gate, or {@code null}
   */
  public record Scan(
      String ticketId,
      String eventId,
      String scannerId,
      String scanId,
      String mode,
      String gateId) {}
}
