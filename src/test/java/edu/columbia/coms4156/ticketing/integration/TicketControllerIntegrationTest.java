/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.integration;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import edu.columbia.coms4156.ticketing.support.TestDatabase;
import edu.columbia.coms4156.ticketing.support.ValidationWorld;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Internal integration test of the ticket validation web layer: {@code ClientIdentificationFilter}
 * + {@code TicketController} + Jackson JSON mapping + {@code TicketValidationService} +
 * repositories + H2. Checks the HTTP contract (status codes, JSON fields, omitted nulls, error
 * bodies, and the client ID header) that the scenario tests cannot see.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TicketControllerIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private EntityManager entityManager;
  @Autowired private TransactionTemplate transactionTemplate;

  @BeforeEach
  void setUp() {
    ValidationWorld world = new ValidationWorld(OffsetDateTime.now(ZoneOffset.UTC));
    transactionTemplate.executeWithoutResult(
        status -> {
          TestDatabase.clear(entityManager);
          world.entitiesInInsertOrder().forEach(entityManager::persist);
        });
  }

  private ResultActions validate(String json) throws Exception {
    return mockMvc.perform(
        post("/v1/validate-ticket")
            .contentType(MediaType.APPLICATION_JSON)
            .header("X-Client-Id", "gate-scanner-test")
            .content(json));
  }

  private static String body(String ticketId, String scanId, String mode, String gateId) {
    String template =
        """
        {"ticketId": "%s", "eventId": "evt_open", "scannerId": "scanner-1", "scanId": "%s",
         "mode": "%s", "clientTimestamp": "2026-10-04T19:44:20.887Z", "gateId": %s}
        """;
    return template.formatted(
        ticketId, scanId, mode, gateId == null ? "null" : "\"" + gateId + "\"");
  }

  @Test
  void admitResponseHasRedemptionFieldsAndEchoesClientId() throws Exception {
    validate(body("tkt_valid", "scan-1", "REDEEM", "gate-main-north"))
        .andExpect(status().isOk())
        .andExpect(header().string("X-Client-Id", "gate-scanner-test"))
        .andExpect(jsonPath("$.result").value("ADMIT"))
        .andExpect(jsonPath("$.ticketId").value("tkt_valid"))
        .andExpect(jsonPath("$.eventId").value("evt_open"))
        .andExpect(jsonPath("$.mode").value("REDEEM"))
        .andExpect(jsonPath("$.scanId").value("scan-1"))
        .andExpect(jsonPath("$.scannerId").value("scanner-1"))
        .andExpect(jsonPath("$.gate").value("gate-main-north"))
        .andExpect(jsonPath("$.serverRedemptionTime").exists())
        .andExpect(jsonPath("$.serverTime").exists())
        .andExpect(jsonPath("$.replayed").value(false))
        .andExpect(jsonPath("$.firstRedemptionTime").doesNotExist());
  }

  @Test
  void rejectionOmitsRedemptionFields() throws Exception {
    validate(body("tkt_missing", "scan-1", "REDEEM", null))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result").value("NOT_FOUND"))
        .andExpect(jsonPath("$.gate").doesNotExist())
        .andExpect(jsonPath("$.serverRedemptionTime").doesNotExist())
        .andExpect(jsonPath("$.firstRedemptionTime").doesNotExist());
  }

  @Test
  void alreadyUsedResponseHasFirstRedemption() throws Exception {
    validate(body("tkt_used", "scan-1", "VERIFY", null))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result").value("ALREADY_USED"))
        .andExpect(jsonPath("$.firstRedemptionTime").exists())
        .andExpect(jsonPath("$.gate").value("gate-main-north"));
  }

  @Test
  void invalidFieldReturnsBadRequestBody() throws Exception {
    validate(body("tkt_valid", "scan-1", "SCAN", null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("INVALID_REQUEST"))
        .andExpect(jsonPath("$.message", containsString("mode")));
  }

  @Test
  void malformedJsonReturnsBadRequestBody() throws Exception {
    validate("{not json")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("INVALID_REQUEST"))
        .andExpect(jsonPath("$.message").value("Request body is missing or is not valid JSON"));
  }

  @Test
  void missingBodyReturnsBadRequestBody() throws Exception {
    mockMvc
        .perform(post("/v1/validate-ticket").contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("INVALID_REQUEST"));
  }

  @Test
  void reusedScanIdReturnsConflictBody() throws Exception {
    validate(body("tkt_valid", "scan-1", "VERIFY", null)).andExpect(status().isOk());

    validate(body("tkt_used", "scan-1", "VERIFY", null))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("SCAN_ID_CONFLICT"))
        .andExpect(jsonPath("$.scanId").value("scan-1"))
        .andExpect(jsonPath("$.message").exists());
  }

  @Test
  void scannerActivityListsScansNewestFirst() throws Exception {
    validate(body("tkt_valid", "scan-1", "VERIFY", null));
    validate(body("tkt_valid", "scan-2", "REDEEM", null));

    mockMvc
        .perform(get("/v1/scanners/{id}/scans", "scanner-1").param("eventId", "evt_open"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.scannerId").value("scanner-1"))
        .andExpect(jsonPath("$.eventId").value("evt_open"))
        .andExpect(jsonPath("$.totalScans").value(2))
        .andExpect(jsonPath("$.resultCounts.VALID").value(1))
        .andExpect(jsonPath("$.resultCounts.ADMIT").value(1))
        .andExpect(jsonPath("$.scans.length()").value(2))
        .andExpect(jsonPath("$.scans[0].scanId").value("scan-2"));
  }

  @Test
  void scannerActivityRejectsNonNumericLimit() throws Exception {
    mockMvc
        .perform(get("/v1/scanners/{id}/scans", "scanner-1").param("limit", "abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("INVALID_REQUEST"))
        .andExpect(jsonPath("$.message").value("limit has an invalid value"));
  }

  @Test
  void requestWithoutClientIdIsAnonymous() throws Exception {
    mockMvc
        .perform(get("/v1/scanners/{id}/scans", "scanner-1"))
        .andExpect(status().isOk())
        .andExpect(header().string("X-Client-Id", "anonymous"))
        .andExpect(jsonPath("$.eventId").doesNotExist());
  }
}
