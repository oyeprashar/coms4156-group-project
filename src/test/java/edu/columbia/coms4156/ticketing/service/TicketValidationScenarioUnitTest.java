/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.columbia.coms4156.ticketing.entity.TicketStatus;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationRequest;
import edu.columbia.coms4156.ticketing.support.InMemoryValidationStores;
import edu.columbia.coms4156.ticketing.support.ValidationWorld;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * Runs the shared {@link TicketValidationScenarios} against in-memory repository test doubles.
 * This is the class test for {@link TicketValidationService}: each test makes a sequence of calls
 * on one service instance, and the stores carry state between calls.
 */
class TicketValidationScenarioUnitTest extends TicketValidationScenarios {

  private final InMemoryValidationStores stores = new InMemoryValidationStores();
  private final TicketValidationService service =
      new TicketValidationService(
          stores.ticketRepository(),
          stores.scanRepository(),
          stores.gateRepository(),
          new AdmissionPolicy(Duration.ofHours(24), Duration.ofHours(12)),
          Clock.systemUTC());

  @Override
  protected TicketValidationService service() {
    return service;
  }

  @Override
  protected void store(ValidationWorld world) {
    stores.load(world);
  }

  @Override
  protected TicketStatus ticketStatus(String ticketId) {
    return stores.ticket(ticketId).getStatus();
  }

  // Class test: every processed scan is stored once with its scanner ID and result.
  @Test
  void everyScanIsLoggedWithScannerAndResult() {
    service.validateTicket(
        new TicketValidationRequest(
            ValidationWorld.VALID_TICKET, ValidationWorld.OPEN_EVENT, null, "scanner-A", "s1",
            "VERIFY", null, null));
    service.validateTicket(
        new TicketValidationRequest(
            "tkt_missing", ValidationWorld.OPEN_EVENT, null, "scanner-B", "s2", "REDEEM", null,
            null));

    assertEquals(2, stores.scans().size());
    assertEquals("scanner-A", stores.scans().get("s1").getScannerId());
    assertEquals("VALID", stores.scans().get("s1").getResult());
    assertEquals("scanner-B", stores.scans().get("s2").getScannerId());
    assertEquals("NOT_FOUND", stores.scans().get("s2").getResult());
  }
}
