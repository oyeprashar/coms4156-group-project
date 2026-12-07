package edu.columbia.coms4156.ticketing.repository;

import edu.columbia.coms4156.ticketing.entity.ReservationEntity;
import edu.columbia.coms4156.ticketing.entity.ReservationStatus;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Provides database access to ticket reservations. */
@Repository
public interface ReservationRepository extends JpaRepository<ReservationEntity, String> {

  /**
   * Loads a reservation and locks its row until the transaction ends, so concurrent requests that
   * change its status are applied one at a time.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from ReservationEntity r where r.reservationId = :reservationId")
  Optional<ReservationEntity> findByIdForUpdate(@Param("reservationId") String reservationId);

  /**
   * Loads and locks reservations in a status whose hold ended at or before a time. The hold
   * expiry job uses this to find HELD reservations whose tickets should go back on sale.
   * AI Generated (Claude Code, Claude Opus 5.5).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select r from ReservationEntity r where r.status = :status and r.expiresAt <= :cutoff"
          + " order by r.expiresAt, r.reservationId")
  List<ReservationEntity> findExpiredForUpdate(
      @Param("status") ReservationStatus status, @Param("cutoff") OffsetDateTime cutoff);
}
