/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.columbia.coms4156.ticketing.entity.TicketStatus;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationRequest;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationResponse;
import edu.columbia.coms4156.ticketing.repository.TicketRepository;
import edu.columbia.coms4156.ticketing.repository.TicketScanRepository;
import edu.columbia.coms4156.ticketing.service.TicketValidationService;
import edu.columbia.coms4156.ticketing.support.TestDatabase;
import edu.columbia.coms4156.ticketing.support.ValidationWorld;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Internal integration test of {@code TicketValidationService} + {@code TicketRepository}'s
 * pessimistic row lock + the database: several scanner instances redeem the same ticket at the
 * same moment, as at a crowded entrance, and exactly one of them may be admitted.
 */
@SpringBootTest
class ConcurrentRedemptionIntegrationTest {

  private static final int SCANNERS = 8;

  @Autowired private TicketValidationService service;
  @Autowired private TicketRepository ticketRepository;
  @Autowired private TicketScanRepository scanRepository;
  @Autowired private EntityManager entityManager;
  @Autowired private TransactionTemplate transactionTemplate;

  private ExecutorService executor;

  @BeforeEach
  void setUp() {
    ValidationWorld world = new ValidationWorld(OffsetDateTime.now(ZoneOffset.UTC));
    transactionTemplate.executeWithoutResult(
        status -> {
          TestDatabase.clear(entityManager);
          world.entitiesInInsertOrder().forEach(entityManager::persist);
        });
    executor = Executors.newFixedThreadPool(SCANNERS);
  }

  @AfterEach
  void tearDown() {
    executor.shutdownNow();
  }

  @Test
  void onlyOneOfManySimultaneousRedemptionsIsAdmitted() throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    List<Future<TicketValidationResponse>> futures = new ArrayList<>();
    for (int i = 0; i < SCANNERS; i++) {
      String scanner = "scanner-" + i;
      Callable<TicketValidationResponse> redeem =
          () -> {
            start.await();
            return service.validateTicket(
                new TicketValidationRequest(
                    ValidationWorld.VALID_TICKET, ValidationWorld.OPEN_EVENT, null, scanner,
                    "scan-" + scanner, "REDEEM", null, ValidationWorld.MAIN_GATE));
          };
      futures.add(executor.submit(redeem));
    }
    start.countDown();

    List<String> results = new ArrayList<>();
    for (Future<TicketValidationResponse> future : futures) {
      results.add(future.get(30, TimeUnit.SECONDS).result());
    }
    Map<String, Long> counts =
        results.stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));

    assertEquals(1L, counts.get("ADMIT"));
    assertEquals(SCANNERS - 1L, counts.get("ALREADY_USED"));
    assertEquals(
        TicketStatus.REDEEMED,
        ticketRepository.findById(ValidationWorld.VALID_TICKET).orElseThrow().getStatus());
    assertEquals(SCANNERS, scanRepository.count());
  }
}
