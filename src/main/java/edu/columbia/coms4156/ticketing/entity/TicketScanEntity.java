/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed and edited by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/**
 * One processed ticket scan, stored for every call to the ticket validation endpoint.
 *
 * <p>The scan ID is the primary key, so a scanner that retries a request with the same scan ID
 * gets back the stored result instead of a second decision. The scanner ID records which client
 * instance sent the scan, which lets the service tell gate scanner instances apart. Ticket and
 * event IDs are stored as plain values rather than foreign keys because scans of unknown tickets
 * are recorded too.
 */
@Entity
@Table(
    name = "ticket_scans",
    indexes = {
      @Index(name = "idx_ticket_scans_scanner", columnList = "scanner_id, server_time"),
      @Index(name = "idx_ticket_scans_ticket", columnList = "ticket_id")
    })
public class TicketScanEntity {

  @Id
  @Column(name = "scan_id", length = 64)
  private String scanId;

  @Column(name = "ticket_id", nullable = false, length = 64)
  private String ticketId;

  @Column(name = "event_id", nullable = false, length = 64)
  private String eventId;

  @Column(name = "reservation_id", length = 64)
  private String reservationId;

  @Column(name = "scanner_id", nullable = false, length = 64)
  private String scannerId;

  @Column(name = "gate_id", length = 64)
  private String gateId;

  @Column(nullable = false, length = 16)
  private String mode;

  @Column(nullable = false, length = 32)
  private String result;

  @Column(name = "client_timestamp")
  private OffsetDateTime clientTimestamp;

  @Column(name = "server_time", nullable = false)
  private OffsetDateTime serverTime;

  @Column(name = "redemption_time")
  private OffsetDateTime redemptionTime;

  @Column(name = "redemption_gate", length = 64)
  private String redemptionGate;

  /** Required by JPA. */
  protected TicketScanEntity() {}

  /**
   * Creates a scan record.
   *
   * @param scanId client-generated scan identifier, unique per scan attempt
   * @param ticketId scanned ticket ID, which may not exist
   * @param eventId event the scanner is admitting people to
   * @param reservationId optional reservation ID sent by the scanner
   * @param scannerId identifier of the scanner instance that sent the scan
   * @param gateId optional gate the scan was made at
   * @param mode VERIFY or REDEEM
   * @param result validation result code
   * @param clientTimestamp scanner clock time, stored for auditing only
   * @param serverTime time the service processed the scan
   * @param redemptionTime redemption time for ADMIT, or the first redemption for ALREADY_USED
   * @param redemptionGate gate of that redemption, if known
   */
  public TicketScanEntity(
      String scanId,
      String ticketId,
      String eventId,
      String reservationId,
      String scannerId,
      String gateId,
      String mode,
      String result,
      OffsetDateTime clientTimestamp,
      OffsetDateTime serverTime,
      OffsetDateTime redemptionTime,
      String redemptionGate) {
    this.scanId = scanId;
    this.ticketId = ticketId;
    this.eventId = eventId;
    this.reservationId = reservationId;
    this.scannerId = scannerId;
    this.gateId = gateId;
    this.mode = mode;
    this.result = result;
    this.clientTimestamp = clientTimestamp;
    this.serverTime = serverTime;
    this.redemptionTime = redemptionTime;
    this.redemptionGate = redemptionGate;
  }

  public String getScanId() {
    return scanId;
  }

  public String getTicketId() {
    return ticketId;
  }

  public String getEventId() {
    return eventId;
  }

  public String getReservationId() {
    return reservationId;
  }

  public String getScannerId() {
    return scannerId;
  }

  public String getGateId() {
    return gateId;
  }

  public String getMode() {
    return mode;
  }

  public String getResult() {
    return result;
  }

  public OffsetDateTime getClientTimestamp() {
    return clientTimestamp;
  }

  public OffsetDateTime getServerTime() {
    return serverTime;
  }

  public OffsetDateTime getRedemptionTime() {
    return redemptionTime;
  }

  public String getRedemptionGate() {
    return redemptionGate;
  }
}
