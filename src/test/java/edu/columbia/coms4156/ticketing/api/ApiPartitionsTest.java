/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.api;

import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;

import edu.columbia.coms4156.ticketing.support.ValidationWorld;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Equivalence partition and boundary API tests for Operations 1, 2, 3 and 5, added in the second
 * iteration to complement {@code TicketingApiTest}. Partition IDs (A1-*, A2-*, A3-*, A5-*) refer
 * to docs/TESTING.md. The world has three upcoming events (in 2 hours, 3 hours, and 3 days) and
 * one past event, each with 50 of 100 tickets available.
 */
class ApiPartitionsTest extends ApiTestSupport {

  private static final String STOREFRONT = "storefront-api";

  @Nested
  class SearchEvents {

    private ValidatableResponse search(String query) {
      return client(STOREFRONT).get("/v1/events" + query).then();
    }

    // A1-1: no filters returns only upcoming events.
    @Test
    void noFiltersReturnsUpcomingEventsOnly() {
      search("").statusCode(200).body("count", equalTo(3)).body("events", hasSize(3));
    }

    // A1-2: page and pageSize boundaries.
    @ParameterizedTest
    @CsvSource({"page=0&pageSize=1, 1", "page=2&pageSize=1, 1", "page=3&pageSize=1, 0",
        "pageSize=100, 3"})
    void validPagination(String query, int size) {
      search("?" + query).statusCode(200).body("count", equalTo(3)).body("events", hasSize(size));
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "pageSize=0", "pageSize=101", "page=abc"})
    void invalidPagination(String query) {
      search("?" + query).statusCode(400);
    }

    // A1-3: price boundaries (negative, zero, equal, inverted).
    @ParameterizedTest
    @CsvSource({"minPrice=0, 3", "minPrice=150&maxPrice=150, 3", "minPrice=150.01, 0",
        "maxPrice=49.99, 0", "maxPrice=50, 3"})
    void validPrices(String query, int count) {
      search("?" + query).statusCode(200).body("count", equalTo(count));
    }

    @ParameterizedTest
    @ValueSource(strings = {"minPrice=-0.01", "maxPrice=-1", "minPrice=100&maxPrice=99.99"})
    void invalidPrices(String query) {
      search("?" + query).statusCode(400);
    }

    // A1-4: date range boundaries.
    @Test
    void invalidAndMalformedDates() {
      search("?startDate=2027-05-02&endDate=2027-05-01").statusCode(400);
      search("?startDate=05-01-2027").statusCode(400);
    }

    // A1-5: text filters are case-insensitive; wildcard characters are literal.
    @ParameterizedTest
    @CsvSource({"city, new york, 3", "city, Chicago, 0", "category, CONCERT, 3",
        "keyword, coldplay, 1", "keyword, %, 0", "keyword, _, 0"})
    void textFilters(String name, String value, int count) {
      client(STOREFRONT)
          .queryParam(name, value)
          .get("/v1/events")
          .then()
          .statusCode(200)
          .body("count", equalTo(count));
    }
  }

  @Nested
  class ReserveTickets {

    private ValidatableResponse reserveRaw(String json) {
      return client(STOREFRONT).body(json).post("/v1/reservations").then();
    }

    private String json(String eventId, int quantity, String customerId) {
      String template =
          """
          {"eventId": "%s", "quantity": %d, "customerId": "%s"}
          """;
      return template.formatted(eventId, quantity, customerId);
    }

    // A2-1: quantity boundaries: 0 and -1 invalid, 1 and all available valid, available+1 409.
    @ParameterizedTest
    @ValueSource(ints = {-1, 0})
    void nonPositiveQuantityIsRejected(int quantity) {
      reserveRaw(json(ValidationWorld.OPEN_EVENT, quantity, "c")).statusCode(400);
    }

    @ParameterizedTest
    @CsvSource({"1, 49", "50, 0"})
    void quantityUpToAvailabilityIsHeld(int quantity, int remaining) {
      reserveRaw(json(ValidationWorld.OPEN_EVENT, quantity, "c"))
          .statusCode(201)
          .body("status", equalTo("HELD"))
          .body("remainingTickets", equalTo(remaining));
    }

    @Test
    void quantityAboveAvailabilityConflicts() {
      reserveRaw(json(ValidationWorld.OPEN_EVENT, 51, "c"))
          .statusCode(409)
          .body("error", equalTo("INSUFFICIENT_AVAILABILITY"))
          .body("availableQuantity", equalTo(50));
    }

    // A2-2: missing IDs, unknown event, started event, malformed body.
    @ParameterizedTest
    @ValueSource(
        strings = {
          "{\"quantity\": 1, \"customerId\": \"c\"}",
          "{\"eventId\": \"evt_open\", \"quantity\": 1}",
          "{\"eventId\": \"  \", \"quantity\": 1, \"customerId\": \"c\"}",
          "{\"eventId\": \"evt_open\", \"quantity\": \"two\", \"customerId\": \"c\"}"
        })
    void invalidBodiesAreRejected(String json) {
      reserveRaw(json).statusCode(400);
    }

    @Test
    void unknownEventIsNotFound() {
      reserveRaw(json("evt_missing", 1, "c")).statusCode(404);
    }

    @Test
    void startedEventIsNotOnSale() {
      reserveRaw(json(ValidationWorld.PAST_EVENT, 1, "c"))
          .statusCode(409)
          .body("error", equalTo("EVENT_ALREADY_STARTED"))
          .body("eventId", equalTo(ValidationWorld.PAST_EVENT));
    }
  }

  private static String confirmBody(String customerId, String key) {
    return "{\"customerId\": \"%s\", \"paymentReference\": \"P\", \"idempotencyKey\": \"%s\"}"
        .formatted(customerId, key);
  }

  @Nested
  class ConfirmReservation {

    private ValidatableResponse confirm(String reservationId, String json) {
      return client(STOREFRONT)
          .body(json)
          .post("/v1/reservations/{id}/confirm", reservationId)
          .then();
    }

    // A3-1: each required field missing -> 400.
    @ParameterizedTest
    @ValueSource(
        strings = {
          "{\"paymentReference\": \"P\", \"idempotencyKey\": \"k\"}",
          "{\"customerId\": \"c\", \"idempotencyKey\": \"k\"}",
          "{\"customerId\": \"c\", \"paymentReference\": \"P\"}",
          "{\"customerId\": \" \", \"paymentReference\": \"P\", \"idempotencyKey\": \"k\"}"
        })
    void missingFieldsAreRejected(String json) {
      String reservationId = reserve(STOREFRONT, ValidationWorld.OPEN_EVENT, 1, "c");
      confirm(reservationId, json).statusCode(400);
    }

    // A3-2: unknown reservation, other customer, cancelled reservation.
    @Test
    void stateAndOwnershipErrors() {
      String body = confirmBody("c", "k");
      confirm("res_missing", body).statusCode(404).body("error", equalTo("RESERVATION_NOT_FOUND"));

      String reservationId = reserve(STOREFRONT, ValidationWorld.OPEN_EVENT, 1, "owner");
      confirm(reservationId, body).statusCode(403).body("error", equalTo("RESERVATION_NOT_OWNED"));

      client(STOREFRONT).body("{\"customerId\": \"owner\"}")
          .post("/v1/reservations/{id}/cancel", reservationId).then().statusCode(200);
      confirm(reservationId,
              "{\"customerId\": \"owner\", \"paymentReference\": \"P\", \"idempotencyKey\": \"k\"}")
          .statusCode(409)
          .body("error", equalTo("RESERVATION_CANCELLED"));
    }

    // A3-3: same key replays, different key conflicts.
    @Test
    void idempotencyKeyPartitions() {
      String reservationId = reserve(STOREFRONT, ValidationWorld.OPEN_EVENT, 2, "c");
      String body = confirmBody("c", "k");
      String firstTicket =
          confirm(reservationId, body).statusCode(200).body("tickets", hasSize(2))
              .extract().path("tickets[0].ticketId");

      confirm(reservationId, body)
          .statusCode(200)
          .body("tickets[0].ticketId", equalTo(firstTicket));
      confirm(reservationId,
              "{\"customerId\": \"c\", \"paymentReference\": \"P\", \"idempotencyKey\": \"k2\"}")
          .statusCode(409)
          .body("error", equalTo("ALREADY_CONFIRMED"));
    }
  }

  @Nested
  class CancelReservation {

    private ValidatableResponse cancel(String reservationId, String customerId) {
      String body = customerId == null ? "{}" : "{\"customerId\": \"" + customerId + "\"}";
      return client(STOREFRONT)
          .body(body)
          .post("/v1/reservations/{id}/cancel", reservationId)
          .then();
    }

    // A5-1: customerId missing or blank.
    @Test
    void missingCustomerIsRejected() {
      String reservationId = reserve(STOREFRONT, ValidationWorld.OPEN_EVENT, 1, "c");
      cancel(reservationId, null).statusCode(400);
      cancel(reservationId, " ").statusCode(400);
    }

    // A5-2: valid cancel restores inventory; a second cancel is rejected (regression for the
    // HTTP 500 bug found by static analysis).
    @Test
    void cancelOnceThenRejectRepeat() {
      String reservationId = reserve(STOREFRONT, ValidationWorld.OPEN_EVENT, 4, "c");

      cancel(reservationId, "c")
          .statusCode(200)
          .body("releasedTickets", equalTo(4))
          .body("availableTickets", equalTo(50));
      cancel(reservationId, "c")
          .statusCode(409)
          .body("error", equalTo("RESERVATION_ALREADY_CANCELLED"));
    }

    // A5-3: unknown, other customer, confirmed.
    @Test
    void stateAndOwnershipErrors() {
      cancel("res_missing", "c").statusCode(404);

      String reservationId = reserve(STOREFRONT, ValidationWorld.OPEN_EVENT, 1, "owner");
      cancel(reservationId, "intruder").statusCode(403);
      confirmFirstTicket(STOREFRONT, reservationId, "owner");
      cancel(reservationId, "owner")
          .statusCode(409)
          .body("error", equalTo("RESERVATION_ALREADY_CONFIRMED"));
    }

    // A5-4: every error body has error, a readable message, and the reservation ID.
    // AI Generated (Claude Sonnet 5.5).
    @Test
    void errorBodiesIncludeReadableMessage() {
      cancel("res_missing", "c")
          .statusCode(404)
          .body("error", equalTo("RESERVATION_NOT_FOUND"))
          .body("message", not(emptyOrNullString()))
          .body("reservationId", equalTo("res_missing"));

      String reservationId = reserve(STOREFRONT, ValidationWorld.OPEN_EVENT, 1, "owner");
      cancel(reservationId, "intruder")
          .statusCode(403)
          .body("message", not(emptyOrNullString()));
      cancel(reservationId, "owner").statusCode(200);
      cancel(reservationId, "owner")
          .statusCode(409)
          .body("error", equalTo("RESERVATION_ALREADY_CANCELLED"))
          .body("message", not(emptyOrNullString()))
          .body("reservationId", equalTo(reservationId));
    }

    // A5-4: a request with no body at all is a 400 with the specific message, and it does not
    // change the reservation; malformed JSON is also a 400.
    @Test
    void missingOrMalformedBodyIsRejectedWithoutSideEffects() {
      String reservationId = reserve(STOREFRONT, ValidationWorld.OPEN_EVENT, 1, "c");

      client(STOREFRONT)
          .post("/v1/reservations/{id}/cancel", reservationId)
          .then()
          .statusCode(400)
          .body("error", equalTo("customerId is required"));
      client(STOREFRONT)
          .body("{not json")
          .post("/v1/reservations/{id}/cancel", reservationId)
          .then()
          .statusCode(400);

      cancel(reservationId, "c").statusCode(200).body("releasedTickets", equalTo(1));
    }
  }
}
