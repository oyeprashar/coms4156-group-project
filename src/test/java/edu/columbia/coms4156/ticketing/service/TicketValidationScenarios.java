/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import static edu.columbia.coms4156.ticketing.support.ValidationWorld.CANCELLED_TICKET;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.CONFIRMED_RESERVATION;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.EARLIER_SCANNER;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.FUTURE_EVENT;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.FUTURE_TICKET;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.MAIN_GATE;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.OPEN_EVENT;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.OTHER_GATE;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.OTHER_RESERVATION_TICKET;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.PAST_EVENT;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.PAST_TICKET;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.RELEASED_RESERVATION_TICKET;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.SECOND_OPEN_EVENT;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.USED_TICKET;
import static edu.columbia.coms4156.ticketing.support.ValidationWorld.VALID_TICKET;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.columbia.coms4156.ticketing.entity.TicketStatus;
import edu.columbia.coms4156.ticketing.pojo.ScannerActivityResponse;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationRequest;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationResponse;
import edu.columbia.coms4156.ticketing.support.ValidationWorld;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ticket validation scenarios written once and run twice, an example of test reuse.
 *
 * <ul>
 *   <li>{@link TicketValidationScenarioUnitTest} runs them against Mockito-backed in-memory
 *       repositories (test doubles), testing {@link TicketValidationService} as a class.
 *   <li>{@link TicketValidationScenarioIntegrationTest} runs the same tests with the
 *       test doubles replaced by the real JPA repositories and the H2 database.
 * </ul>
 *
 * <p>Each scenario names the equivalence partition it covers; see docs/TESTING.md.
 */
abstract class TicketValidationScenarios {

  protected ValidationWorld world;
  private final AtomicInteger scanCounter = new AtomicInteger();

  /** Returns the service under test, wired to the subclass's repositories. */
  protected abstract TicketValidationService service();

  /** Loads the world into the subclass's repositories. */
  protected abstract void store(ValidationWorld world);

  /** Reads a ticket's current status from the subclass's repositories. */
  protected abstract TicketStatus ticketStatus(String ticketId);

  @BeforeEach
  void createWorld() {
    world = new ValidationWorld(OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
    store(world);
  }

  private String nextScanId() {
    return "scan-" + scanCounter.incrementAndGet();
  }

  private TicketValidationResponse scan(
      String ticketId, String eventId, String reservationId, String mode, String gateId) {
    return service()
        .validateTicket(
            new TicketValidationRequest(
                ticketId, eventId, reservationId, "scanner-1", nextScanId(), mode,
                "2026-10-04T19:44:20.887Z", gateId));
  }

  private TicketValidationResponse redeem(String ticketId, String eventId) {
    return scan(ticketId, eventId, null, "REDEEM", MAIN_GATE);
  }

  // Partition: valid ticket, VERIFY mode -> VALID, ticket unchanged.
  @Test
  void verifyValidTicketReturnsValidWithoutRedeeming() {
    TicketValidationResponse response = scan(VALID_TICKET, OPEN_EVENT, null, "VERIFY", MAIN_GATE);

    assertEquals("VALID", response.result());
    assertEquals("VERIFY", response.mode());
    assertNull(response.serverRedemptionTime());
    assertNull(response.gate());
    assertFalse(response.replayed());
    assertEquals(TicketStatus.ISSUED, ticketStatus(VALID_TICKET));
  }

  // Partition: valid ticket, REDEEM mode -> ADMIT with redemption time and gate; ticket used.
  @Test
  void redeemValidTicketAdmitsAndMarksUsed() {
    TicketValidationResponse response = redeem(VALID_TICKET, OPEN_EVENT);

    assertEquals("ADMIT", response.result());
    assertEquals(VALID_TICKET, response.ticketId());
    assertEquals(OPEN_EVENT, response.eventId());
    assertEquals(MAIN_GATE, response.gate());
    assertNotNull(response.serverRedemptionTime());
    assertEquals(response.serverTime(), response.serverRedemptionTime());
    assertEquals(TicketStatus.REDEEMED, ticketStatus(VALID_TICKET));
  }

  // Partition: optional gate absent -> gate check skipped, ADMIT without a gate.
  @Test
  void redeemWithoutGateAdmits() {
    TicketValidationResponse response = scan(VALID_TICKET, OPEN_EVENT, null, "REDEEM", null);

    assertEquals("ADMIT", response.result());
    assertNull(response.gate());
  }

  // Partition: ticket redeemed by this service earlier -> ALREADY_USED with first redemption.
  @Test
  void secondRedeemReturnsAlreadyUsedWithFirstRedemption() {
    TicketValidationResponse first = redeem(VALID_TICKET, OPEN_EVENT);
    TicketValidationResponse second = scan(VALID_TICKET, OPEN_EVENT, null, "REDEEM", null);

    assertEquals("ALREADY_USED", second.result());
    assertEquals(first.serverRedemptionTime(), second.firstRedemptionTime());
    assertEquals(MAIN_GATE, second.gate());
    assertNull(second.serverRedemptionTime());
  }

  // Partition: used ticket in VERIFY mode -> ALREADY_USED (staff see it cannot be used).
  @Test
  void verifyUsedTicketReturnsAlreadyUsed() {
    TicketValidationResponse response = scan(USED_TICKET, OPEN_EVENT, null, "VERIFY", null);

    assertEquals("ALREADY_USED", response.result());
    assertEquals(world.usedAt(), response.firstRedemptionTime());
    assertEquals(MAIN_GATE, response.gate());
  }

  // Partition: ticket ID that does not exist -> NOT_FOUND.
  @Test
  void unknownTicketIsNotFound() {
    assertEquals("NOT_FOUND", redeem("tkt_missing", OPEN_EVENT).result());
  }

  // Partition: ticket for another event -> WRONG_EVENT, ticket unchanged.
  @Test
  void ticketForAnotherEventIsWrongEvent() {
    assertEquals("WRONG_EVENT", redeem(VALID_TICKET, SECOND_OPEN_EVENT).result());
    assertEquals(TicketStatus.ISSUED, ticketStatus(VALID_TICKET));
  }

  // Partition: reservation ID sent and matches -> accepted.
  @Test
  void matchingReservationIsAccepted() {
    TicketValidationResponse response =
        scan(VALID_TICKET, OPEN_EVENT, CONFIRMED_RESERVATION, "REDEEM", MAIN_GATE);

    assertEquals("ADMIT", response.result());
  }

  // Partition: reservation ID sent and differs -> WRONG_RESERVATION.
  @Test
  void ticketFromAnotherReservationIsWrongReservation() {
    TicketValidationResponse response =
        scan(OTHER_RESERVATION_TICKET, OPEN_EVENT, CONFIRMED_RESERVATION, "REDEEM", MAIN_GATE);

    assertEquals("WRONG_RESERVATION", response.result());
    assertEquals(TicketStatus.ISSUED, ticketStatus(OTHER_RESERVATION_TICKET));
  }

  // Partition: ticket status CANCELLED -> CANCELLED.
  @Test
  void cancelledTicketIsRejected() {
    assertEquals("CANCELLED", redeem(CANCELLED_TICKET, OPEN_EVENT).result());
  }

  // Partition: ticket ISSUED but its reservation was released -> CANCELLED.
  @Test
  void ticketOfReleasedReservationIsRejected() {
    assertEquals("CANCELLED", redeem(RELEASED_RESERVATION_TICKET, OPEN_EVENT).result());
  }

  // Partition: gate sent that belongs to another venue -> WRONG_GATE.
  @Test
  void gateAtAnotherVenueIsWrongGate() {
    TicketValidationResponse response = scan(VALID_TICKET, OPEN_EVENT, null, "REDEEM", OTHER_GATE);

    assertEquals("WRONG_GATE", response.result());
    assertEquals(TicketStatus.ISSUED, ticketStatus(VALID_TICKET));
  }

  // Partition: gate sent that does not exist -> WRONG_GATE.
  @Test
  void unknownGateIsWrongGate() {
    assertEquals(
        "WRONG_GATE", scan(VALID_TICKET, OPEN_EVENT, null, "VERIFY", "gate-nowhere").result());
  }

  // Partition: before the admission window -> NOT_YET_VALID.
  @Test
  void ticketBeforeEntryOpensIsNotYetValid() {
    assertEquals("NOT_YET_VALID", redeem(FUTURE_TICKET, FUTURE_EVENT).result());
    assertEquals(TicketStatus.ISSUED, ticketStatus(FUTURE_TICKET));
  }

  // Partition: after the admission window -> EXPIRED.
  @Test
  void ticketAfterEntryClosesIsExpired() {
    assertEquals("EXPIRED", redeem(PAST_TICKET, PAST_EVENT).result());
  }

  // Check order: event mismatch is reported before the ticket's cancelled status.
  @Test
  void wrongEventIsCheckedBeforeCancellation() {
    assertEquals("WRONG_EVENT", redeem(CANCELLED_TICKET, SECOND_OPEN_EVENT).result());
  }

  // Check order: a used ticket is reported as used even at the wrong gate.
  @Test
  void alreadyUsedIsCheckedBeforeGate() {
    assertEquals(
        "ALREADY_USED", scan(USED_TICKET, OPEN_EVENT, null, "REDEEM", OTHER_GATE).result());
  }

  // Check order: the gate is checked before the admission window.
  @Test
  void gateIsCheckedBeforeAdmissionWindow() {
    assertEquals(
        "WRONG_GATE", scan(FUTURE_TICKET, FUTURE_EVENT, null, "REDEEM", OTHER_GATE).result());
  }

  // Partition: retried scan ID with the same payload -> stored result, replayed=true.
  @Test
  void retriedScanReturnsStoredResult() {
    TicketValidationRequest request =
        new TicketValidationRequest(
            VALID_TICKET, OPEN_EVENT, null, "scanner-1", "scan-retry", "REDEEM", null, MAIN_GATE);

    TicketValidationResponse first = service().validateTicket(request);
    TicketValidationResponse retry = service().validateTicket(request);

    assertEquals("ADMIT", first.result());
    assertEquals("ADMIT", retry.result());
    assertTrue(retry.replayed());
    assertEquals(first.serverRedemptionTime(), retry.serverRedemptionTime());
    assertEquals(first.serverTime(), retry.serverTime());
  }

  // Partition: scan ID reused for a different ticket -> SCAN_ID_CONFLICT.
  @Test
  void reusedScanIdForAnotherTicketConflicts() {
    service()
        .validateTicket(
            new TicketValidationRequest(
                VALID_TICKET, OPEN_EVENT, null, "scanner-1", "scan-dup", "VERIFY", null, null));

    ScanConflictException exception =
        assertThrows(
            ScanConflictException.class,
            () ->
                service()
                    .validateTicket(
                        new TicketValidationRequest(
                            USED_TICKET, OPEN_EVENT, null, "scanner-1", "scan-dup", "VERIFY",
                            null, null)));
    assertEquals("scan-dup", exception.getScanId());
  }

  // Seeded redemption keeps the scanner that redeemed it (multi-instance tracking).
  @Test
  void seededRedemptionRecordsEarlierScanner() {
    assertEquals(TicketStatus.REDEEMED, ticketStatus(USED_TICKET));
    assertEquals(EARLIER_SCANNER, world.tickets().stream()
        .filter(t -> t.getTicketId().equals(USED_TICKET))
        .findFirst()
        .orElseThrow()
        .getRedeemedScannerId());
  }

  /** Activity is only available where scans are queryable; see the subclasses. */
  protected ScannerActivityResponse activity(String scannerId) {
    return service().getScannerActivity(scannerId, null, 50);
  }
}
