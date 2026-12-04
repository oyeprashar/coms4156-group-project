/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import edu.columbia.coms4156.ticketing.support.ValidationWorld;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Class tests for the ticket and reservation entities' state-changing methods, checking that the
 * fields each method sets stay consistent with the getters.
 */
class TicketEntityTest {

  private ValidationWorld world;
  private OffsetDateTime now;

  @BeforeEach
  void setUp() {
    now = OffsetDateTime.now(ZoneOffset.UTC);
    world = new ValidationWorld(now);
  }

  private TicketEntity ticket(String id) {
    return world.tickets().stream()
        .filter(t -> t.getTicketId().equals(id))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void newTicketIsIssuedAndUnredeemed() {
    TicketEntity ticket = ticket(ValidationWorld.VALID_TICKET);

    assertEquals(TicketStatus.ISSUED, ticket.getStatus());
    assertEquals(ValidationWorld.OPEN_EVENT, ticket.getEvent().getEventId());
    assertEquals(ValidationWorld.CONFIRMED_RESERVATION, ticket.getReservation().getReservationId());
    assertEquals(now.minusHours(1), ticket.getIssuedAt());
    assertNull(ticket.getRedeemedAt());
    assertNull(ticket.getRedeemedGateId());
    assertNull(ticket.getRedeemedScannerId());
  }

  @Test
  void redeemRecordsTimeGateAndScanner() {
    TicketEntity ticket = ticket(ValidationWorld.VALID_TICKET);

    ticket.redeem(now, "gate-1", "scanner-1");

    assertEquals(TicketStatus.REDEEMED, ticket.getStatus());
    assertEquals(now, ticket.getRedeemedAt());
    assertEquals("gate-1", ticket.getRedeemedGateId());
    assertEquals("scanner-1", ticket.getRedeemedScannerId());
  }

  @Test
  void redeemWithoutGateLeavesGateEmpty() {
    TicketEntity ticket = ticket(ValidationWorld.VALID_TICKET);

    ticket.redeem(now, null, "scanner-1");

    assertNull(ticket.getRedeemedGateId());
  }

  @Test
  void confirmedReservationKeepsPaymentDetails() {
    ReservationEntity reservation = ticket(ValidationWorld.VALID_TICKET).getReservation();

    assertEquals(ReservationStatus.CONFIRMED, reservation.getStatus());
    assertEquals("PAY_WORLD", reservation.getPaymentReference());
    assertEquals("key-" + ValidationWorld.CONFIRMED_RESERVATION,
        reservation.getConfirmIdempotencyKey());
    assertEquals(now.minusHours(1), reservation.getConfirmedAt());
  }

  @Test
  void gateBelongsToVenue() {
    GateEntity gate = world.gates().get(0);

    assertEquals(ValidationWorld.MAIN_GATE, gate.getGateId());
    assertEquals(ValidationWorld.MAIN_VENUE, gate.getVenue().getVenueId());
    assertEquals("North entrance", gate.getName());
  }
}
