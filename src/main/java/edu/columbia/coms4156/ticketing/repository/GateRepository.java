/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.repository;

import edu.columbia.coms4156.ticketing.entity.GateEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Provides database access to venue entrance gates. */
@Repository
public interface GateRepository extends JpaRepository<GateEntity, String> {

  /**
   * Checks whether a gate exists at a venue.
   *
   * @param gateId gate identifier sent by a scanner
   * @param venueId venue of the event being admitted
   * @return {@code true} if the gate belongs to the venue
   */
  boolean existsByGateIdAndVenueVenueId(String gateId, String venueId);
}
