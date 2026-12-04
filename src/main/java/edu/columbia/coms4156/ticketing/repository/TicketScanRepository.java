/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.repository;

import edu.columbia.coms4156.ticketing.entity.TicketScanEntity;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Provides database access to the ticket scan log written by ticket validation. */
@Repository
public interface TicketScanRepository extends JpaRepository<TicketScanEntity, String> {

  /** Returns a scanner instance's most recent scans, newest first. */
  List<TicketScanEntity> findByScannerIdOrderByServerTimeDescScanIdAsc(
      String scannerId, Pageable pageable);

  /** Returns a scanner instance's most recent scans for one event, newest first. */
  List<TicketScanEntity> findByScannerIdAndEventIdOrderByServerTimeDescScanIdAsc(
      String scannerId, String eventId, Pageable pageable);

  /**
   * Counts a scanner instance's scans by result code.
   *
   * @return rows of {@code [result, count]}
   */
  @Query(
      "select s.result, count(s) from TicketScanEntity s where s.scannerId = :scannerId"
          + " group by s.result")
  List<Object[]> countResultsByScanner(@Param("scannerId") String scannerId);

  /**
   * Counts a scanner instance's scans for one event by result code.
   *
   * @return rows of {@code [result, count]}
   */
  @Query(
      "select s.result, count(s) from TicketScanEntity s where s.scannerId = :scannerId"
          + " and s.eventId = :eventId group by s.result")
  List<Object[]> countResultsByScannerAndEvent(
      @Param("scannerId") String scannerId, @Param("eventId") String eventId);
}
