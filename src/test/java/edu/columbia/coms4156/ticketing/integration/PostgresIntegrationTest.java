/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.columbia.coms4156.ticketing.config.SeedDataRefresher;
import edu.columbia.coms4156.ticketing.entity.EventEntity;
import edu.columbia.coms4156.ticketing.entity.InventoryEntity;
import edu.columbia.coms4156.ticketing.entity.ReservationStatus;
import edu.columbia.coms4156.ticketing.pojo.ConfirmReservationRequest;
import edu.columbia.coms4156.ticketing.pojo.ReservationRequest;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationRequest;
import edu.columbia.coms4156.ticketing.repository.EventRepository;
import edu.columbia.coms4156.ticketing.repository.GateRepository;
import edu.columbia.coms4156.ticketing.repository.InventoryRepository;
import edu.columbia.coms4156.ticketing.repository.ReservationRepository;
import edu.columbia.coms4156.ticketing.service.EventService;
import edu.columbia.coms4156.ticketing.service.HoldExpiryService;
import edu.columbia.coms4156.ticketing.service.ReservationService;
import edu.columbia.coms4156.ticketing.service.TicketValidationService;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * External integration test against a real PostgreSQL 17 database (the database used in local
 * development and in the cloud) started with Testcontainers. It checks what the H2 tests cannot:
 * that Hibernate's schema works on PostgreSQL, that the PostgreSQL-specific {@code db/seed.sql}
 * file loads, and that the custom queries, case-insensitive search, and {@code SELECT ... FOR
 * UPDATE} row locks behave correctly on PostgreSQL. Skipped automatically when Docker is not
 * available; GitHub Actions runners have Docker, so it always runs in CI.
 *
 * <p>{@code @DirtiesContext} closes this test's Spring context after the class, while the
 * container is still running. Without it, the cached context is closed at JVM exit after the
 * container has stopped, and dropping the schema waits on a dead connection for many minutes.
 */
@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext
@SpringBootTest(
    properties = {
      "spring.datasource.driver-class-name=org.postgresql.Driver",
      "spring.sql.init.mode=always",
      "spring.sql.init.data-locations=classpath:db/seed.sql",
      "spring.jpa.defer-datasource-initialization=true"
    })
class PostgresIntegrationTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

  @Autowired private EventRepository eventRepository;
  @Autowired private InventoryRepository inventoryRepository;
  @Autowired private ReservationRepository reservationRepository;
  @Autowired private GateRepository gateRepository;
  @Autowired private EventService eventService;
  @Autowired private ReservationService reservationService;
  @Autowired private TicketValidationService validationService;
  @Autowired private HoldExpiryService holdExpiryService;
  @Autowired private SeedDataRefresher seedDataRefresher;
  @Autowired private EntityManager entityManager;
  @Autowired private TransactionTemplate transactionTemplate;

  // External resource: db/seed.sql (a file) loaded into PostgreSQL.
  @Test
  void seedFileLoadsWithRelativeEventTimes() {
    assertEquals(11, eventRepository.count());
    assertEquals(5, gateRepository.count());
    assertTrue(gateRepository.existsByGateIdAndVenueVenueId("gate-msg-north", "venue_001"));

    OffsetDateTime demoStart =
        eventRepository.findById("evt_gate_demo").orElseThrow().getStartTime();
    Duration untilStart = Duration.between(OffsetDateTime.now(ZoneOffset.UTC), demoStart);
    assertTrue(
        untilStart.compareTo(Duration.ofMinutes(100)) > 0
            && untilStart.compareTo(Duration.ofMinutes(121)) < 0,
        "evt_gate_demo should start about two hours after seeding, was " + untilStart);
  }

  // PostgreSQL query behaviour: lower(), LIKE escaping, and timestamptz comparison.
  @Test
  void searchRunsOnPostgres() {
    Page<EventEntity> newYork =
        eventService.searchEvents("NEW YORK", "Concert", null, null, null, null, null, 0, 100);
    Page<EventEntity> literalPercent =
        eventService.searchEvents(null, null, null, null, null, null, "%", 0, 100);

    assertEquals(5, newYork.getTotalElements());
    assertEquals(0, literalPercent.getTotalElements());
    assertTrue(
        newYork.getContent().stream()
            .allMatch(e -> e.getStartTime().isAfter(OffsetDateTime.now(ZoneOffset.UTC))));
  }

  // Full flow on PostgreSQL: reserve -> confirm -> redeem -> already used.
  @Test
  void purchaseAndEntryFlowOnPostgres() {
    String reservationId =
        reservationService
            .reserveTickets(new ReservationRequest("evt_gate_demo", 1, "cust_pg"))
            .reservationId();
    String ticketId =
        reservationService
            .confirmReservation(reservationId, new ConfirmReservationRequest("cust_pg", "P", "k"))
            .tickets()
            .get(0)
            .ticketId();

    String first = redeem(ticketId, "pg-scan-1", "scanner-pg-1");
    String second = redeem(ticketId, "pg-scan-2", "scanner-pg-2");

    assertEquals("ADMIT", first);
    assertEquals("ALREADY_USED", second);
    assertEquals(
        1L,
        validationService.getScannerActivity("scanner-pg-2", "evt_gate_demo", 10)
            .resultCounts().get("ALREADY_USED"));
  }

  // PostgreSQL row locks: concurrent redemptions of one ticket admit exactly once.
  @Test
  void rowLockAdmitsOnceOnPostgres() {
    String reservationId =
        reservationService
            .reserveTickets(new ReservationRequest("evt_gate_demo", 1, "cust_lock"))
            .reservationId();
    String ticketId =
        reservationService
            .confirmReservation(
                reservationId, new ConfirmReservationRequest("cust_lock", "P", "k"))
            .tickets()
            .get(0)
            .ticketId();

    List<CompletableFuture<String>> futures = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      String scanner = "scanner-lock-" + i;
      futures.add(
          CompletableFuture.supplyAsync(() -> redeem(ticketId, "lock-" + scanner, scanner)));
    }
    long admitted = futures.stream().map(CompletableFuture::join).filter("ADMIT"::equals).count();

    assertEquals(1, admitted);
  }

  // Hold expiry query on PostgreSQL timestamptz values.
  @Test
  void holdExpiryReleasesOverdueHoldOnPostgres() {
    String reservationId =
        reservationService
            .reserveTickets(new ReservationRequest("evt_002", 3, "cust_expire"))
            .reservationId();
    final int availableAfterHold =
        inventoryRepository.findById("evt_002").orElseThrow().getAvailableTickets();
    transactionTemplate.executeWithoutResult(
        status ->
            entityManager
                .createQuery(
                    "update ReservationEntity r set r.expiresAt = :past"
                        + " where r.reservationId = :id")
                .setParameter("past", OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1))
                .setParameter("id", reservationId)
                .executeUpdate());

    assertTrue(holdExpiryService.expireHolds() >= 1);

    assertEquals(
        ReservationStatus.EXPIRED,
        reservationRepository.findById(reservationId).orElseThrow().getStatus());
    assertEquals(
        availableAfterHold + 3,
        inventoryRepository.findById("evt_002").orElseThrow().getAvailableTickets());
  }

  // Scheduled seed refresh (SeedDataRefresher), as on a Cloud Run instance that has run for
  // hours: a demo event that has already started is moved forward again, and its stock is
  // topped up only below 100 tickets (boundary: 100 left = unchanged, 99 left = restocked).
  // Sold tickets and existing reservations are kept.
  @Test
  void seedRefreshKeepsDemoEventUpcomingAndInStock() {
    final long reservationsBefore = reservationRepository.count();
    setDemoState("now() - interval '20 hours'", 500, 100);

    seedDataRefresher.refresh();

    Duration untilStart =
        Duration.between(
            OffsetDateTime.now(ZoneOffset.UTC),
            eventRepository.findById("evt_gate_demo").orElseThrow().getStartTime());
    assertTrue(
        untilStart.compareTo(Duration.ofMinutes(119)) > 0
            && untilStart.compareTo(Duration.ofMinutes(121)) < 0,
        "a stale demo event should start two hours after the refresh, was " + untilStart);
    InventoryEntity atThreshold = inventoryRepository.findById("evt_gate_demo").orElseThrow();
    assertEquals(100, atThreshold.getAvailableTickets());
    assertEquals(500, atThreshold.getTotalTickets());

    setDemoState("now() + interval '2 hours'", 500, 99);
    seedDataRefresher.refresh();

    InventoryEntity restocked = inventoryRepository.findById("evt_gate_demo").orElseThrow();
    assertEquals(500, restocked.getAvailableTickets());
    assertEquals(401 + 500, restocked.getTotalTickets(), "the 401 sold tickets stay sold");
    assertEquals(reservationsBefore, reservationRepository.count());
  }

  private void setDemoState(String startTimeSql, int total, int available) {
    transactionTemplate.executeWithoutResult(
        status -> {
          entityManager
              .createNativeQuery(
                  "update events set start_time = " + startTimeSql
                      + " where event_id = 'evt_gate_demo'")
              .executeUpdate();
          entityManager
              .createNativeQuery(
                  "update inventory set total_tickets = ?1, available_tickets = ?2"
                      + " where event_id = 'evt_gate_demo'")
              .setParameter(1, total)
              .setParameter(2, available)
              .executeUpdate();
        });
  }

  private String redeem(String ticketId, String scanId, String scannerId) {
    return validationService
        .validateTicket(
            new TicketValidationRequest(
                ticketId, "evt_gate_demo", null, scannerId, scanId, "REDEEM", null,
                "gate-msg-north"))
        .result();
  }
}
