/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.columbia.coms4156.ticketing.support.ValidationWorld;
import io.restassured.response.ValidatableResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * API tests for {@code POST /v1/validate-ticket} and {@code GET /v1/scanners/{scannerId}/scans}
 * over real HTTP. Partition IDs (A4-*, A6-*) refer to docs/TESTING.md. Includes multiple client
 * instances and data that persists between requests.
 */
class TicketValidationApiTest extends ApiTestSupport {

  private static final String SCANNER_CLIENT = "gate-scanner-api";

  private ValidatableResponse validate(String json) {
    return client(SCANNER_CLIENT).body(json).post("/v1/validate-ticket").then();
  }

  private static String scanJson(
      String ticketId, String scannerId, String scanId, String mode, String gateId) {
    String template =
        """
        {"ticketId": "%s", "eventId": "%s", "scannerId": "%s", "scanId": "%s", "mode": "%s",
         "clientTimestamp": "2026-10-04T19:44:20.887Z", "gateId": "%s"}
        """;
    return template.formatted(
        ticketId, ValidationWorld.OPEN_EVENT, scannerId, scanId, mode, gateId);
  }

  // A4-1: complete purchase lifecycle through the API, then entry.
  @Test
  void ticketBoughtThroughApiIsVerifiedThenRedeemedOnce() {
    String reservationId = reserve("storefront-1", ValidationWorld.OPEN_EVENT, 1, "cust_api");
    String ticketId = confirmFirstTicket("storefront-1", reservationId, "cust_api");

    validate(scanJson(ticketId, "scanner-1", "s-1", "VERIFY", ValidationWorld.MAIN_GATE))
        .statusCode(200)
        .body("result", equalTo("VALID"));
    validate(scanJson(ticketId, "scanner-1", "s-2", "REDEEM", ValidationWorld.MAIN_GATE))
        .statusCode(200)
        .body("result", equalTo("ADMIT"))
        .body("gate", equalTo(ValidationWorld.MAIN_GATE))
        .body("serverRedemptionTime", notNullValue());
    // Persistence: a later request sees the redemption stored by the earlier one.
    validate(scanJson(ticketId, "scanner-2", "s-3", "REDEEM", ValidationWorld.MAIN_GATE))
        .statusCode(200)
        .body("result", equalTo("ALREADY_USED"))
        .body("firstRedemptionTime", notNullValue());
  }

  // A4-2: every result code over HTTP.
  static Stream<Arguments> resultCodes() {
    return Stream.of(
        Arguments.of("tkt_missing", ValidationWorld.OPEN_EVENT, "REDEEM", "NOT_FOUND"),
        Arguments.of(ValidationWorld.VALID_TICKET, ValidationWorld.SECOND_OPEN_EVENT, "REDEEM",
            "WRONG_EVENT"),
        Arguments.of(ValidationWorld.CANCELLED_TICKET, ValidationWorld.OPEN_EVENT, "REDEEM",
            "CANCELLED"),
        Arguments.of(ValidationWorld.USED_TICKET, ValidationWorld.OPEN_EVENT, "VERIFY",
            "ALREADY_USED"),
        Arguments.of(ValidationWorld.FUTURE_TICKET, ValidationWorld.FUTURE_EVENT, "REDEEM",
            "NOT_YET_VALID"),
        Arguments.of(ValidationWorld.PAST_TICKET, ValidationWorld.PAST_EVENT, "REDEEM", "EXPIRED"),
        Arguments.of(ValidationWorld.VALID_TICKET, ValidationWorld.OPEN_EVENT, "verify", "VALID"),
        Arguments.of(ValidationWorld.VALID_TICKET, ValidationWorld.OPEN_EVENT, "REDEEM", "ADMIT"));
  }

  @ParameterizedTest(name = "{0} for {1} in {2} -> {3}")
  @MethodSource("resultCodes")
  void returnsEachResultCode(String ticketId, String eventId, String mode, String expected) {
    validate(
            """
            {"ticketId": "%s", "eventId": "%s", "scannerId": "scanner-1", "scanId": "s-1",
             "mode": "%s"}
            """
                .formatted(ticketId, eventId, mode))
        .statusCode(200)
        .body("result", equalTo(expected));
  }

  // A4-3: optional fields with the WRONG_RESERVATION and WRONG_GATE results.
  @Test
  void optionalReservationAndGateAreChecked() {
    validate(
            """
            {"ticketId": "tkt_other_res", "eventId": "evt_open", "reservationId": "res_confirmed",
             "scannerId": "scanner-1", "scanId": "s-1", "mode": "VERIFY"}
            """)
        .statusCode(200)
        .body("result", equalTo("WRONG_RESERVATION"));
    validate(scanJson(ValidationWorld.VALID_TICKET, "scanner-1", "s-2", "VERIFY",
            ValidationWorld.OTHER_GATE))
        .statusCode(200)
        .body("result", equalTo("WRONG_GATE"));
  }

  // A4-4: invalid inputs -> 400 INVALID_REQUEST.
  @ParameterizedTest
  @ValueSource(
      strings = {
        "{}",
        "{\"eventId\": \"evt_open\", \"scannerId\": \"s\", \"scanId\": \"x\","
            + " \"mode\": \"VERIFY\"}",
        "{\"ticketId\": \"t\", \"scannerId\": \"s\", \"scanId\": \"x\", \"mode\": \"VERIFY\"}",
        "{\"ticketId\": \"t\", \"eventId\": \"e\", \"scanId\": \"x\", \"mode\": \"VERIFY\"}",
        "{\"ticketId\": \"t\", \"eventId\": \"e\", \"scannerId\": \"s\", \"mode\": \"VERIFY\"}",
        "{\"ticketId\": \"t\", \"eventId\": \"e\", \"scannerId\": \"s\", \"scanId\": \"x\"}",
        "{\"ticketId\": \"t\", \"eventId\": \"e\", \"scannerId\": \"s\", \"scanId\": \"x\","
            + " \"mode\": \"ENTER\"}",
        "{\"ticketId\": \"t\", \"eventId\": \"e\", \"scannerId\": \"s\", \"scanId\": \"x\","
            + " \"mode\": \"VERIFY\", \"clientTimestamp\": \"10/04/2026\"}",
        "{\"ticketId\": \"   \", \"eventId\": \"e\", \"scannerId\": \"s\", \"scanId\": \"x\","
            + " \"mode\": \"VERIFY\"}",
        "not json"
      })
  void invalidRequestsAreRejected(String json) {
    validate(json).statusCode(400).body("error", equalTo("INVALID_REQUEST"));
  }

  // A4-5: ID length boundary over HTTP (64 accepted, 65 rejected).
  @Test
  void idLengthBoundary() {
    String id64 = "t".repeat(64);
    validate(scanJson(id64, "scanner-1", "s-64", "VERIFY", ValidationWorld.MAIN_GATE))
        .statusCode(200)
        .body("result", equalTo("NOT_FOUND"));
    validate(scanJson(id64 + "t", "scanner-1", "s-65", "VERIFY", ValidationWorld.MAIN_GATE))
        .statusCode(400)
        .body("message", containsString("ticketId must be at most 64 characters"));
  }

  // A4-6: retry with the same scan ID is replayed; reuse for another ticket conflicts.
  @Test
  void retriedScanIsReplayedAndReusedScanIdConflicts() {
    String json =
        scanJson(ValidationWorld.VALID_TICKET, "scanner-1", "s-retry", "REDEEM",
            ValidationWorld.MAIN_GATE);
    String firstTime =
        validate(json).statusCode(200).body("replayed", equalTo(false))
            .extract().path("serverRedemptionTime");

    validate(json)
        .statusCode(200)
        .body("result", equalTo("ADMIT"))
        .body("replayed", equalTo(true))
        .body("serverRedemptionTime", equalTo(firstTime));
    validate(scanJson(ValidationWorld.SECOND_VALID_TICKET, "scanner-1", "s-retry", "REDEEM",
            ValidationWorld.MAIN_GATE))
        .statusCode(409)
        .body("error", equalTo("SCAN_ID_CONFLICT"))
        .body("scanId", equalTo("s-retry"));
  }

  // A4-7: two scanner client instances redeem the same ticket at once; one is admitted.
  @Test
  void twoScannerInstancesRacingForOneTicket() {
    List<CompletableFuture<String>> results = new ArrayList<>();
    for (String scanner : List.of("scanner-north", "scanner-south")) {
      results.add(
          CompletableFuture.supplyAsync(
              () ->
                  client("gate-" + scanner)
                      .body(scanJson(ValidationWorld.VALID_TICKET, scanner, "scan-" + scanner,
                          "REDEEM", ValidationWorld.MAIN_GATE))
                      .post("/v1/validate-ticket")
                      .then()
                      .statusCode(200)
                      .extract()
                      .<String>path("result")));
    }
    List<String> codes = results.stream().map(CompletableFuture::join).sorted().toList();

    assertEquals(List.of("ADMIT", "ALREADY_USED"), codes);
  }

  // A6-1: scans are attributed to the scanner instance that sent them.
  @Test
  void activityIsTrackedPerScannerInstance() {
    validate(scanJson(ValidationWorld.VALID_TICKET, "scanner-north", "n-1", "REDEEM",
        ValidationWorld.MAIN_GATE));
    validate(scanJson(ValidationWorld.VALID_TICKET, "scanner-south", "s-1", "REDEEM",
        ValidationWorld.MAIN_GATE));
    validate(scanJson("tkt_missing", "scanner-south", "s-2", "REDEEM",
        ValidationWorld.MAIN_GATE));

    client(SCANNER_CLIENT)
        .get("/v1/scanners/{id}/scans", "scanner-north")
        .then()
        .statusCode(200)
        .body("totalScans", equalTo(1))
        .body("resultCounts.ADMIT", equalTo(1))
        .body("eventId", nullValue());
    client(SCANNER_CLIENT)
        .queryParam("eventId", ValidationWorld.OPEN_EVENT)
        .queryParam("limit", 1)
        .get("/v1/scanners/{id}/scans", "scanner-south")
        .then()
        .statusCode(200)
        .body("totalScans", equalTo(2))
        .body("resultCounts.ALREADY_USED", equalTo(1))
        .body("resultCounts.NOT_FOUND", equalTo(1))
        .body("scans", hasSize(1));
  }

  // A6-2: limit boundaries over HTTP.
  @ParameterizedTest
  @ValueSource(strings = {"0", "501", "-5", "abc"})
  void activityRejectsInvalidLimits(String limit) {
    client(SCANNER_CLIENT)
        .queryParam("limit", limit)
        .get("/v1/scanners/{id}/scans", "scanner-1")
        .then()
        .statusCode(400)
        .body("error", equalTo("INVALID_REQUEST"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"1", "500"})
  void activityAcceptsBoundaryLimits(String limit) {
    client(SCANNER_CLIENT)
        .queryParam("limit", limit)
        .get("/v1/scanners/{id}/scans", "scanner-unused")
        .then()
        .statusCode(200)
        .body("totalScans", equalTo(0))
        .body("scans", hasSize(0));
  }
}
