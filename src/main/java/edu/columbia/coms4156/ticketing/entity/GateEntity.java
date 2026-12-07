/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed and edited by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * An entrance gate at a venue. Ticket validation (Operation 4) uses gates to reject a ticket that
 * is scanned at a gate belonging to a different venue than the ticket's event.
 */
@Entity
@Table(name = "venue_gates")
public class GateEntity {

  @Id
  @Column(name = "gate_id")
  private String gateId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "venue_id", nullable = false)
  private VenueEntity venue;

  @Column(nullable = false)
  private String name;

  /** Required by JPA. */
  protected GateEntity() {}

  /**
   * Creates a gate at a venue.
   *
   * @param gateId unique gate identifier, as printed on the scanner's configuration
   * @param venue venue the gate belongs to
   * @param name human-readable gate name
   */
  public GateEntity(String gateId, VenueEntity venue, String name) {
    this.gateId = gateId;
    this.venue = venue;
    this.name = name;
  }

  public String getGateId() {
    return gateId;
  }

  public VenueEntity getVenue() {
    return venue;
  }

  public String getName() {
    return name;
  }
}
