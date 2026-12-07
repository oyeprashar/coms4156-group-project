package edu.columbia.coms4156.ticketing.repository;

import edu.columbia.coms4156.ticketing.entity.TicketEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Provides database access to issued tickets. */
@Repository
public interface TicketRepository extends JpaRepository<TicketEntity, String> {

  /** Returns the tickets issued for a reservation, ordered by ticket ID. */
  List<TicketEntity> findByReservationReservationIdOrderByTicketId(String reservationId);

  /**
   * Loads a ticket and locks its row until the transaction ends, so two scanners redeeming the
   * same ticket at once are applied one at a time and only one of them is admitted.
   * AI Generated (Claude Code, Claude Opus 5.5) for Operation 4.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select t from TicketEntity t where t.ticketId = :ticketId")
  Optional<TicketEntity> findByIdForUpdate(@Param("ticketId") String ticketId);
}
