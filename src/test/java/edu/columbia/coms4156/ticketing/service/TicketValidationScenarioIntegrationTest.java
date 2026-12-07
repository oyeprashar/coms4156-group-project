/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.columbia.coms4156.ticketing.entity.TicketStatus;
import edu.columbia.coms4156.ticketing.pojo.ScannerActivityResponse;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationRequest;
import edu.columbia.coms4156.ticketing.repository.TicketRepository;
import edu.columbia.coms4156.ticketing.support.TestDatabase;
import edu.columbia.coms4156.ticketing.support.ValidationWorld;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Internal integration test: reuses every scenario in {@link TicketValidationScenarios}, with the
 * in-memory test doubles replaced by the real {@code TicketRepository}, {@code
 * TicketScanRepository}, {@code GateRepository}, JPA entities, and the H2 database. It checks
 * that the service, repositories, entity mappings, and row locking work together.
 */
@SpringBootTest
class TicketValidationScenarioIntegrationTest extends TicketValidationScenarios {

  @Autowired private TicketValidationService service;
  @Autowired private TicketRepository ticketRepository;
  @Autowired private EntityManager entityManager;
  @Autowired private TransactionTemplate transactionTemplate;

  @Override
  protected TicketValidationService service() {
    return service;
  }

  @Override
  protected void store(ValidationWorld world) {
    transactionTemplate.executeWithoutResult(
        status -> {
          TestDatabase.clear(entityManager);
          world.entitiesInInsertOrder().forEach(entityManager::persist);
        });
  }

  @Override
  protected TicketStatus ticketStatus(String ticketId) {
    return ticketRepository.findById(ticketId).orElseThrow().getStatus();
  }

  // Integration with TicketScanRepository's custom queries: activity is grouped per scanner.
  @Test
  void scannerActivityIsSeparatedPerScannerInstance() {
    service.validateTicket(
        new TicketValidationRequest(
            ValidationWorld.VALID_TICKET, ValidationWorld.OPEN_EVENT, null, "scanner-A", "a-1",
            "REDEEM", null, null));
    service.validateTicket(
        new TicketValidationRequest(
            ValidationWorld.VALID_TICKET, ValidationWorld.OPEN_EVENT, null, "scanner-B", "b-1",
            "REDEEM", null, null));
    service.validateTicket(
        new TicketValidationRequest(
            "tkt_missing", ValidationWorld.OPEN_EVENT, null, "scanner-B", "b-2", "REDEEM", null,
            null));

    ScannerActivityResponse scannerA = activity("scanner-A");
    ScannerActivityResponse scannerB = service.getScannerActivity(
        "scanner-B", ValidationWorld.OPEN_EVENT, 1);

    assertEquals(1, scannerA.totalScans());
    assertEquals(1L, scannerA.resultCounts().get("ADMIT"));
    assertEquals(2, scannerB.totalScans());
    assertEquals(1L, scannerB.resultCounts().get("ALREADY_USED"));
    assertEquals(1L, scannerB.resultCounts().get("NOT_FOUND"));
    assertEquals(1, scannerB.scans().size());
  }
}
