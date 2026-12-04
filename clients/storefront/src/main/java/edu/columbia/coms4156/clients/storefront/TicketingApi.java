/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * The storefront's HTTP client for the ticketing service. It uses only the documented endpoints
 * (search, reserve, confirm, cancel) and reads only documented JSON fields, ignoring any others,
 * so it works with any server that implements the same API.
 *
 * <p>Every request carries an {@code X-Client-Id} header with this storefront instance's ID.
 */
public class TicketingApi {

  /** Largest page size the service accepts. */
  static final int PAGE_SIZE = 100;

  private static final int CONFIRM_ATTEMPTS = 3;

  private final HttpClient http;
  private final ObjectMapper json = new ObjectMapper();
  private final String baseUrl;
  private final String clientId;

  /**
   * Creates the client.
   *
   * @param baseUrl service URL such as {@code https://ticketing-xyz.a.run.app}
   * @param clientId this storefront instance's ID, sent in {@code X-Client-Id}
   */
  public TicketingApi(String baseUrl, String clientId) {
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    this.clientId = clientId;
    this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
  }

  /**
   * Returns every upcoming event matching the query, reading all result pages.
   *
   * @param query search filters
   * @return matching events in the service's order (by start time)
   */
  public List<EventSummary> searchAll(SearchQuery query) {
    List<EventSummary> events = new ArrayList<>();
    for (int page = 0; ; page++) {
      JsonNode body = send(get("/v1/events?" + query.toQueryString(page, PAGE_SIZE)));
      for (JsonNode item : body.path("events")) {
        events.add(toEvent(item));
      }
      long total = body.path("count").asLong(0);
      if (body.path("events").isEmpty() || events.size() >= total) {
        return events;
      }
    }
  }

  /**
   * Places a hold on tickets ({@code POST /v1/reservations}).
   *
   * @return the new hold
   */
  public Hold reserve(String eventId, int quantity, String customerId) {
    ObjectNode request = json.createObjectNode();
    request.put("eventId", eventId);
    request.put("quantity", quantity);
    request.put("customerId", customerId);
    JsonNode body = send(post("/v1/reservations", request));
    return new Hold(
        body.path("reservationId").asText(),
        body.path("eventId").asText(),
        body.path("quantity").asInt(),
        body.path("status").asText(),
        body.path("expiresAt").asText(),
        body.path("remainingTickets").asInt());
  }

  /**
   * Confirms a hold ({@code POST /v1/reservations/{id}/confirm}). Network failures are retried
   * with the same idempotency key, so a retry can never issue a second set of tickets.
   *
   * @return the issued ticket IDs
   */
  public List<String> confirm(
      String reservationId, String customerId, String paymentReference, String idempotencyKey) {
    ObjectNode request = json.createObjectNode();
    request.put("customerId", customerId);
    request.put("paymentReference", paymentReference);
    request.put("idempotencyKey", idempotencyKey);
    HttpRequest httpRequest = post("/v1/reservations/" + reservationId + "/confirm", request);

    ApiException lastFailure = null;
    for (int attempt = 1; attempt <= CONFIRM_ATTEMPTS; attempt++) {
      try {
        JsonNode body = send(httpRequest);
        List<String> tickets = new ArrayList<>();
        for (JsonNode ticket : body.path("tickets")) {
          tickets.add(ticket.path("ticketId").asText());
        }
        return tickets;
      } catch (ApiException exception) {
        if (exception.getStatus() != 0 && exception.getStatus() < 500) {
          throw exception;
        }
        lastFailure = exception;
        pause(200L * attempt);
      }
    }
    throw lastFailure;
  }

  /**
   * Releases a hold ({@code POST /v1/reservations/{id}/cancel}).
   *
   * @return the event's available ticket count after the release
   */
  public int cancel(String reservationId, String customerId) {
    ObjectNode request = json.createObjectNode();
    request.put("customerId", customerId);
    JsonNode body = send(post("/v1/reservations/" + reservationId + "/cancel", request));
    return body.path("availableTickets").asInt();
  }

  private static void pause(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
    }
  }

  private HttpRequest get(String path) {
    return HttpRequest.newBuilder(URI.create(baseUrl + path))
        .timeout(Duration.ofSeconds(15))
        .header("X-Client-Id", clientId)
        .GET()
        .build();
  }

  private HttpRequest post(String path, JsonNode body) {
    return HttpRequest.newBuilder(URI.create(baseUrl + path))
        .timeout(Duration.ofSeconds(15))
        .header("X-Client-Id", clientId)
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
        .build();
  }

  private JsonNode send(HttpRequest request) {
    HttpResponse<String> response;
    try {
      response = http.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (IOException exception) {
      throw new ApiException(0, "UNREACHABLE", "Cannot reach " + baseUrl + ": " + exception);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new ApiException(0, "INTERRUPTED", "Request interrupted");
    }
    JsonNode body = parse(response.body());
    if (response.statusCode() >= 400) {
      String error = body.path("error").asText("HTTP_" + response.statusCode());
      String message = body.path("message").asText(error);
      throw new ApiException(response.statusCode(), error, message);
    }
    return body;
  }

  private JsonNode parse(String text) {
    try {
      return text == null || text.isBlank() ? json.createObjectNode() : json.readTree(text);
    } catch (IOException exception) {
      return json.createObjectNode();
    }
  }

  private static EventSummary toEvent(JsonNode item) {
    JsonNode venue = item.path("venue");
    JsonNode price = item.path("priceRange");
    return new EventSummary(
        item.path("eventId").asText(),
        item.path("name").asText(),
        item.path("category").asText(),
        venue.path("name").asText(),
        venue.path("city").asText(),
        item.path("startTime").asText(),
        item.path("ticketAvailability").path("availableCount").asInt(),
        price.path("min").decimalValue(),
        price.path("max").decimalValue(),
        price.path("currency").asText("USD"));
  }

  /**
   * A ticket hold returned by the reserve endpoint.
   *
   * @param reservationId reservation ID
   * @param eventId event ID
   * @param quantity tickets held
   * @param status reservation status (HELD)
   * @param expiresAt when the hold ends
   * @param remainingTickets tickets left for the event
   */
  public record Hold(
      String reservationId,
      String eventId,
      int quantity,
      String status,
      String expiresAt,
      int remainingTickets) {}

  /** Returns a price, treating a missing value as zero. */
  static BigDecimal orZero(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }
}
