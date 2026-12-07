/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import edu.columbia.coms4156.ticketing.entity.ReservationEntity;
import edu.columbia.coms4156.ticketing.entity.ReservationStatus;
import edu.columbia.coms4156.ticketing.repository.InventoryRepository;
import edu.columbia.coms4156.ticketing.repository.ReservationRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Releases expired holds (proposal: "a background process releases expired holds so tickets
 * aren't stuck during high-demand sales").
 *
 * <p>A HELD reservation whose hold time has passed is marked EXPIRED and its tickets go back on
 * sale. Each reservation row is locked while it is expired, so a confirmation or cancellation of
 * the same reservation running at the same moment cannot also release or issue its tickets.
 */
@Service
public class HoldExpiryService {

  private final ReservationRepository reservationRepository;
  private final InventoryRepository inventoryRepository;
  private final Clock clock;

  /**
   * Creates the service.
   *
   * @param reservationRepository reservations
   * @param inventoryRepository event inventory
   * @param clock source of the current time
   */
  public HoldExpiryService(
      ReservationRepository reservationRepository,
      InventoryRepository inventoryRepository,
      Clock clock) {
    this.reservationRepository = reservationRepository;
    this.inventoryRepository = inventoryRepository;
    this.clock = clock;
  }

  /**
   * Expires every HELD reservation whose hold ended at or before now.
   *
   * @return the number of reservations expired
   */
  @Transactional
  public int expireHolds() {
    OffsetDateTime now = OffsetDateTime.now(clock);
    List<ReservationEntity> expired =
        reservationRepository.findExpiredForUpdate(ReservationStatus.HELD, now);
    for (ReservationEntity reservation : expired) {
      reservation.setStatus(ReservationStatus.EXPIRED);
      // Save before releasing: releaseTickets clears the persistence context.
      reservationRepository.save(reservation);
      inventoryRepository.releaseTickets(
          reservation.getEvent().getEventId(), reservation.getQuantity());
    }
    return expired.size();
  }
}
