/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import edu.columbia.coms4156.ticketing.config.HoldExpiryScheduler;
import edu.columbia.coms4156.ticketing.entity.EventEntity;
import edu.columbia.coms4156.ticketing.entity.InventoryEntity;
import edu.columbia.coms4156.ticketing.entity.ReservationEntity;
import edu.columbia.coms4156.ticketing.entity.ReservationStatus;
import edu.columbia.coms4156.ticketing.entity.VenueEntity;
import edu.columbia.coms4156.ticketing.pojo.CancelReservationRequest;
import edu.columbia.coms4156.ticketing.pojo.ConfirmReservationRequest;
import edu.columbia.coms4156.ticketing.repository.InventoryRepository;
import edu.columbia.coms4156.ticketing.repository.ReservationRepository;
import edu.columbia.coms4156.ticketing.service.CancellationError;
import edu.columbia.coms4156.ticketing.service.ConfirmationError;
import edu.columbia.coms4156.ticketing.service.HoldExpiryService;
import edu.columbia.coms4156.ticketing.service.ReservationCancellationException;
import edu.columbia.coms4156.ticketing.service.ReservationConfirmationException;
import edu.columbia.coms4156.ticketing.service.ReservationService;
import edu.columbia.coms4156.ticketing.support.TestDatabase;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Internal integration test of {@code HoldExpiryService} with {@code ReservationService}: both
 * share the reservations and inventory tables through {@code ReservationRepository} and {@code
 * InventoryRepository}. After the job expires a hold, confirm and cancel (Operations 3 and 5) must
 * see it as expired and must not release its tickets a second time.
 */
@SpringBootTest
class HoldExpiryIntegrationTest {

  @Autowired private HoldExpiryService holdExpiryService;
  @Autowired private ReservationService reservationService;
  @Autowired private ReservationRepository reservationRepository;
  @Autowired private InventoryRepository inventoryRepository;
  @Autowired private EntityManager entityManager;
  @Autowired private TransactionTemplate transactionTemplate;
  @Autowired private ApplicationContext applicationContext;

  @BeforeEach
  void setUp() {
    transactionTemplate.executeWithoutResult(
        status -> {
          TestDatabase.clear(entityManager);
          OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
          VenueEntity venue = new VenueEntity("venue_hold", "Barclays Center", "Brooklyn");
          entityManager.persist(venue);
          EventEntity event =
              new EventEntity(
                  "evt_hold", "NBA Night", "sports", now.plusDays(10), BigDecimal.ONE,
                  BigDecimal.TEN, "USD", venue);
          entityManager.persist(event);
          entityManager.persist(new InventoryEntity(event, 100, 90));
          entityManager.persist(held("res_overdue", event, 4, now.minusSeconds(1)));
          entityManager.persist(held("res_overdue_2", event, 1, now.minusHours(1)));
          entityManager.persist(held("res_active", event, 5, now.plusMinutes(9)));
        });
  }

  private static ReservationEntity held(
      String id, EventEntity event, int quantity, OffsetDateTime expiresAt) {
    return new ReservationEntity(
        id, event, "cust_hold", quantity, ReservationStatus.HELD, expiresAt);
  }

  private int available() {
    return inventoryRepository.findById("evt_hold").orElseThrow().getAvailableTickets();
  }

  private ReservationStatus status(String id) {
    return reservationRepository.findById(id).orElseThrow().getStatus();
  }

  @Test
  void expiresOnlyOverdueHoldsAndReleasesTheirTickets() {
    assertEquals(2, holdExpiryService.expireHolds());

    assertEquals(ReservationStatus.EXPIRED, status("res_overdue"));
    assertEquals(ReservationStatus.EXPIRED, status("res_overdue_2"));
    assertEquals(ReservationStatus.HELD, status("res_active"));
    assertEquals(95, available());
  }

  @Test
  void runningAgainReleasesNothingMore() {
    holdExpiryService.expireHolds();

    assertEquals(0, holdExpiryService.expireHolds());
    assertEquals(95, available());
  }

  @Test
  void confirmAfterExpiryIsRejectedWithoutSecondRelease() {
    holdExpiryService.expireHolds();

    ReservationConfirmationException exception =
        assertThrows(
            ReservationConfirmationException.class,
            () ->
                reservationService.confirmReservation(
                    "res_overdue", new ConfirmReservationRequest("cust_hold", "PAY", "k1")));

    assertEquals(ConfirmationError.RESERVATION_EXPIRED, exception.getError());
    assertEquals(95, available());
  }

  @Test
  void cancelAfterExpiryIsRejectedWithoutSecondRelease() {
    holdExpiryService.expireHolds();

    ReservationCancellationException exception =
        assertThrows(
            ReservationCancellationException.class,
            () ->
                reservationService.cancelReservation(
                    "res_overdue", new CancelReservationRequest("cust_hold")));

    assertEquals(CancellationError.RESERVATION_EXPIRED, exception.getError());
    assertEquals(95, available());
  }

  @Test
  void schedulerIsDisabledInTests() {
    assertFalse(
        applicationContext.getBeanNamesForType(HoldExpiryScheduler.class).length > 0,
        "ticketing.holds.sweeper-enabled=false should remove the scheduler");
  }
}
