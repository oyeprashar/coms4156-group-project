/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.columbia.coms4156.ticketing.entity.ReservationEntity;
import edu.columbia.coms4156.ticketing.entity.ReservationStatus;
import edu.columbia.coms4156.ticketing.repository.InventoryRepository;
import edu.columbia.coms4156.ticketing.repository.ReservationRepository;
import edu.columbia.coms4156.ticketing.support.ValidationWorld;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Unit tests for {@link HoldExpiryService} with mocked repositories and a fixed clock. */
@ExtendWith(MockitoExtension.class)
class HoldExpiryServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-01T18:00:00Z");

  @Mock private ReservationRepository reservationRepository;
  @Mock private InventoryRepository inventoryRepository;

  private HoldExpiryService service;
  private ValidationWorld world;

  @BeforeEach
  void setUp() {
    service =
        new HoldExpiryService(
            reservationRepository, inventoryRepository, Clock.fixed(NOW, ZoneOffset.UTC));
    world = new ValidationWorld(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
  }

  private ReservationEntity held(String id, int quantity) {
    ReservationEntity anyReservation = world.reservations().get(0);
    return new ReservationEntity(
        id, anyReservation.getEvent(), "cust", quantity, ReservationStatus.HELD,
        OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusMinutes(1));
  }

  // Partition: no overdue holds -> nothing changes.
  @Test
  void noExpiredHoldsDoesNothing() {
    when(reservationRepository.findExpiredForUpdate(
            ReservationStatus.HELD, OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC)))
        .thenReturn(List.of());

    assertEquals(0, service.expireHolds());
    verify(inventoryRepository, never()).releaseTickets(anyString(), anyInt());
  }

  // Partition: several overdue holds -> each expired, saved, then its tickets released.
  @Test
  void expiresEachOverdueHoldAndReleasesItsTickets() {
    ReservationEntity first = held("res_a", 2);
    ReservationEntity second = held("res_b", 3);
    when(reservationRepository.findExpiredForUpdate(
            ReservationStatus.HELD, OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC)))
        .thenReturn(List.of(first, second));

    assertEquals(2, service.expireHolds());

    assertEquals(ReservationStatus.EXPIRED, first.getStatus());
    assertEquals(ReservationStatus.EXPIRED, second.getStatus());
    InOrder order = inOrder(reservationRepository, inventoryRepository);
    order.verify(reservationRepository).save(first);
    order.verify(inventoryRepository).releaseTickets(ValidationWorld.OPEN_EVENT, 2);
    order.verify(reservationRepository).save(second);
    order.verify(inventoryRepository).releaseTickets(ValidationWorld.OPEN_EVENT, 3);
  }
}
