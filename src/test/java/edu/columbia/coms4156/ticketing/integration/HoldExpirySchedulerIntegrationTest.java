/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.integration;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.columbia.coms4156.ticketing.entity.EventEntity;
import edu.columbia.coms4156.ticketing.entity.InventoryEntity;
import edu.columbia.coms4156.ticketing.entity.ReservationEntity;
import edu.columbia.coms4156.ticketing.entity.ReservationStatus;
import edu.columbia.coms4156.ticketing.entity.VenueEntity;
import edu.columbia.coms4156.ticketing.repository.InventoryRepository;
import edu.columbia.coms4156.ticketing.repository.ReservationRepository;
import edu.columbia.coms4156.ticketing.support.TestDatabase;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Internal integration test of Spring's scheduler + {@code HoldExpiryScheduler} + {@code
 * HoldExpiryService}: with the background job enabled, an overdue hold is released without any
 * request. It uses its own in-memory database so the running job cannot affect other test
 * classes, and closes its context afterwards to stop the job.
 */
@SpringBootTest(
    properties = {
      "ticketing.holds.sweeper-enabled=true",
      "ticketing.holds.sweep-interval=PT0.2S",
      "spring.datasource.url=jdbc:h2:mem:scheduler_test;DB_CLOSE_DELAY=-1"
    })
@DirtiesContext
class HoldExpirySchedulerIntegrationTest {

  @Autowired private ReservationRepository reservationRepository;
  @Autowired private InventoryRepository inventoryRepository;
  @Autowired private EntityManager entityManager;
  @Autowired private TransactionTemplate transactionTemplate;

  @Test
  void backgroundJobReleasesOverdueHold() {
    transactionTemplate.executeWithoutResult(
        status -> {
          TestDatabase.clear(entityManager);
          VenueEntity venue = new VenueEntity("venue_sched", "United Center", "Chicago");
          entityManager.persist(venue);
          EventEntity event =
              new EventEntity(
                  "evt_sched", "Bulls Night", "sports",
                  OffsetDateTime.now(ZoneOffset.UTC).plusDays(5), BigDecimal.ONE, BigDecimal.TEN,
                  "USD", venue);
          entityManager.persist(event);
          entityManager.persist(new InventoryEntity(event, 10, 7));
          entityManager.persist(
              new ReservationEntity(
                  "res_sched", event, "cust", 3, ReservationStatus.HELD,
                  OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(1)));
        });

    await()
        .atMost(Duration.ofSeconds(10))
        .until(
            () ->
                reservationRepository.findById("res_sched").orElseThrow().getStatus()
                    == ReservationStatus.EXPIRED);
    assertEquals(10, inventoryRepository.findById("evt_sched").orElseThrow().getAvailableTickets());
  }
}
