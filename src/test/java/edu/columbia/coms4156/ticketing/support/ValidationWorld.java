/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.support;

import edu.columbia.coms4156.ticketing.entity.EventEntity;
import edu.columbia.coms4156.ticketing.entity.GateEntity;
import edu.columbia.coms4156.ticketing.entity.InventoryEntity;
import edu.columbia.coms4156.ticketing.entity.ReservationEntity;
import edu.columbia.coms4156.ticketing.entity.ReservationStatus;
import edu.columbia.coms4156.ticketing.entity.TicketEntity;
import edu.columbia.coms4156.ticketing.entity.TicketStatus;
import edu.columbia.coms4156.ticketing.entity.VenueEntity;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Standard test data for ticket validation, built relative to a time {@code now}. The same
 * object graph is loaded into Mockito-backed in-memory repositories by unit and class tests, and
 * into the H2 database by integration tests, so one set of scenarios runs against both.
 *
 * <p>With the default 24-hour/12-hour admission window: the open event starts in 2 hours (entry
 * open), the future event in 3 days (not yet valid), and the past event 2 days ago (expired).
 */
public final class ValidationWorld {

  public static final String MAIN_VENUE = "venue_main";
  public static final String OTHER_VENUE = "venue_other";
  public static final String MAIN_GATE = "gate-main-north";
  public static final String OTHER_GATE = "gate-other-east";

  public static final String OPEN_EVENT = "evt_open";
  public static final String SECOND_OPEN_EVENT = "evt_open_2";
  public static final String FUTURE_EVENT = "evt_future";
  public static final String PAST_EVENT = "evt_past";

  public static final String CONFIRMED_RESERVATION = "res_confirmed";
  public static final String SECOND_CONFIRMED_RESERVATION = "res_confirmed_2";
  public static final String CANCELLED_RESERVATION = "res_cancelled";

  public static final String VALID_TICKET = "tkt_valid";
  public static final String SECOND_VALID_TICKET = "tkt_valid_2";
  public static final String OTHER_RESERVATION_TICKET = "tkt_other_res";
  public static final String USED_TICKET = "tkt_used";
  public static final String CANCELLED_TICKET = "tkt_cancelled";
  public static final String RELEASED_RESERVATION_TICKET = "tkt_released";
  public static final String FUTURE_TICKET = "tkt_future";
  public static final String PAST_TICKET = "tkt_past";

  public static final String EARLIER_SCANNER = "scanner-earlier";
  public static final String CUSTOMER = "cust_world";

  private final OffsetDateTime now;
  private final OffsetDateTime usedAt;
  private final List<VenueEntity> venues;
  private final List<GateEntity> gates;
  private final List<EventEntity> events;
  private final List<InventoryEntity> inventory;
  private final List<ReservationEntity> reservations;
  private final List<TicketEntity> tickets;

  /**
   * Builds the world.
   *
   * @param now reference time; event times are offsets from it
   */
  public ValidationWorld(OffsetDateTime now) {
    this.now = now;
    this.usedAt = now.minusMinutes(10);

    VenueEntity mainVenue = new VenueEntity(MAIN_VENUE, "Madison Square Garden", "New York");
    VenueEntity otherVenue = new VenueEntity(OTHER_VENUE, "United Center", "Chicago");
    venues = List.of(mainVenue, otherVenue);
    gates =
        List.of(
            new GateEntity(MAIN_GATE, mainVenue, "North entrance"),
            new GateEntity(OTHER_GATE, otherVenue, "East entrance"));

    EventEntity openEvent = event(OPEN_EVENT, "Coldplay Live", now.plusHours(2), mainVenue);
    EventEntity secondOpenEvent =
        event(SECOND_OPEN_EVENT, "Jazz Night", now.plusHours(3), mainVenue);
    EventEntity futureEvent = event(FUTURE_EVENT, "Rock Festival", now.plusDays(3), mainVenue);
    EventEntity pastEvent = event(PAST_EVENT, "Comedy Night", now.minusDays(2), mainVenue);
    events = List.of(openEvent, secondOpenEvent, futureEvent, pastEvent);
    inventory =
        List.of(
            new InventoryEntity(openEvent, 100, 50),
            new InventoryEntity(secondOpenEvent, 100, 50),
            new InventoryEntity(futureEvent, 100, 50),
            new InventoryEntity(pastEvent, 100, 50));

    ReservationEntity confirmed = confirmed(CONFIRMED_RESERVATION, openEvent);
    ReservationEntity secondConfirmed = confirmed(SECOND_CONFIRMED_RESERVATION, openEvent);
    ReservationEntity cancelled =
        new ReservationEntity(
            CANCELLED_RESERVATION, openEvent, CUSTOMER, 1, ReservationStatus.CANCELLED,
            now.minusMinutes(5));
    ReservationEntity futureReservation = confirmed("res_future", futureEvent);
    ReservationEntity pastReservation = confirmed("res_past", pastEvent);
    reservations =
        List.of(confirmed, secondConfirmed, cancelled, futureReservation, pastReservation);

    TicketEntity used = ticket(USED_TICKET, openEvent, confirmed, TicketStatus.ISSUED);
    used.redeem(usedAt, MAIN_GATE, EARLIER_SCANNER);
    tickets =
        List.of(
            ticket(VALID_TICKET, openEvent, confirmed, TicketStatus.ISSUED),
            ticket(SECOND_VALID_TICKET, openEvent, confirmed, TicketStatus.ISSUED),
            ticket(OTHER_RESERVATION_TICKET, openEvent, secondConfirmed, TicketStatus.ISSUED),
            used,
            ticket(CANCELLED_TICKET, openEvent, confirmed, TicketStatus.CANCELLED),
            ticket(RELEASED_RESERVATION_TICKET, openEvent, cancelled, TicketStatus.ISSUED),
            ticket(FUTURE_TICKET, futureEvent, futureReservation, TicketStatus.ISSUED),
            ticket(PAST_TICKET, pastEvent, pastReservation, TicketStatus.ISSUED));
  }

  private static EventEntity event(
      String id, String name, OffsetDateTime start, VenueEntity venue) {
    return new EventEntity(
        id, name, "concert", start, new BigDecimal("50.00"), new BigDecimal("150.00"), "USD",
        venue);
  }

  private ReservationEntity confirmed(String id, EventEntity event) {
    ReservationEntity reservation =
        new ReservationEntity(id, event, CUSTOMER, 2, ReservationStatus.HELD, now.plusMinutes(10));
    reservation.confirm("PAY_WORLD", "key-" + id, now.minusHours(1));
    return reservation;
  }

  private TicketEntity ticket(
      String id, EventEntity event, ReservationEntity reservation, TicketStatus status) {
    return new TicketEntity(id, event, reservation, status, now.minusHours(1));
  }

  /** Returns the reference time the world was built around. */
  public OffsetDateTime now() {
    return now;
  }

  /** Time at which {@link #USED_TICKET} was redeemed. */
  public OffsetDateTime usedAt() {
    return usedAt;
  }

  /** Returns every entity in an order that satisfies foreign keys when persisted. */
  public List<Object> entitiesInInsertOrder() {
    List<Object> all = new java.util.ArrayList<>();
    all.addAll(venues);
    all.addAll(gates);
    all.addAll(events);
    all.addAll(inventory);
    all.addAll(reservations);
    all.addAll(tickets);
    return all;
  }

  /** Returns the venue gates. */
  public List<GateEntity> gates() {
    return gates;
  }

  /** Returns all tickets. */
  public List<TicketEntity> tickets() {
    return tickets;
  }

  /** Returns all reservations. */
  public List<ReservationEntity> reservations() {
    return reservations;
  }
}
