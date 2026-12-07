package edu.columbia.coms4156.ticketing.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Represents a single ticket issued for a confirmed reservation. */
@Entity
@Table(name = "tickets")
public class TicketEntity {

  @Id
  @Column(name = "ticket_id")
  private String ticketId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "event_id", nullable = false)
  private EventEntity event;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "reservation_id", nullable = false)
  private ReservationEntity reservation;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private TicketStatus status;

  @Column(name = "issued_at", nullable = false)
  private OffsetDateTime issuedAt;

  // Redemption fields were added for ticket validation (Operation 4).
  // AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan.
  @Column(name = "redeemed_at")
  private OffsetDateTime redeemedAt;

  @Column(name = "redeemed_gate_id")
  private String redeemedGateId;

  @Column(name = "redeemed_scanner_id")
  private String redeemedScannerId;

  /** Required by JPA. */
  protected TicketEntity() {}

  /** Creates a ticket issued against a reservation. */
  public TicketEntity(
      String ticketId,
      EventEntity event,
      ReservationEntity reservation,
      TicketStatus status,
      OffsetDateTime issuedAt) {

    this.ticketId = ticketId;
    this.event = event;
    this.reservation = reservation;
    this.status = status;
    this.issuedAt = issuedAt;
  }

  public String getTicketId() {
    return ticketId;
  }

  public EventEntity getEvent() {
    return event;
  }

  public ReservationEntity getReservation() {
    return reservation;
  }

  public TicketStatus getStatus() {
    return status;
  }

  public void setStatus(TicketStatus status) {
    this.status = status;
  }

  public OffsetDateTime getIssuedAt() {
    return issuedAt;
  }

  /**
   * Marks the ticket as used for entry. AI Generated (Claude Code, Claude Opus 5.5).
   *
   * @param redeemedAt server time of the redemption
   * @param gateId gate the ticket was redeemed at, or {@code null} if the scanner sent none
   * @param scannerId scanner instance that redeemed the ticket
   */
  public void redeem(OffsetDateTime redeemedAt, String gateId, String scannerId) {
    this.status = TicketStatus.REDEEMED;
    this.redeemedAt = redeemedAt;
    this.redeemedGateId = gateId;
    this.redeemedScannerId = scannerId;
  }

  public OffsetDateTime getRedeemedAt() {
    return redeemedAt;
  }

  public String getRedeemedGateId() {
    return redeemedGateId;
  }

  public String getRedeemedScannerId() {
    return redeemedScannerId;
  }
}
