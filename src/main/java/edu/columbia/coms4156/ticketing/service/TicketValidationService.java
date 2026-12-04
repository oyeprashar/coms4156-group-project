/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed and edited by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import edu.columbia.coms4156.ticketing.entity.ReservationStatus;
import edu.columbia.coms4156.ticketing.entity.TicketEntity;
import edu.columbia.coms4156.ticketing.entity.TicketScanEntity;
import edu.columbia.coms4156.ticketing.entity.TicketStatus;
import edu.columbia.coms4156.ticketing.pojo.ScanSummary;
import edu.columbia.coms4156.ticketing.pojo.ScannerActivityResponse;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationRequest;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationResponse;
import edu.columbia.coms4156.ticketing.repository.GateRepository;
import edu.columbia.coms4156.ticketing.repository.TicketRepository;
import edu.columbia.coms4156.ticketing.repository.TicketScanRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Validates and redeems tickets at venue entrances (Operation 4).
 *
 * <p>Every scan is checked in a fixed order and the first failing check decides the result:
 * the ticket exists, it is for the requested event, it belongs to the requested reservation (if
 * one was sent), it and its reservation are still active, it has not been used, the gate (if
 * sent) is at the event's venue, and entry for the event is open. In REDEEM mode a valid ticket is
 * marked used; in VERIFY mode nothing changes.
 *
 * <p>Each scan is stored with its scan ID and the sending scanner's ID. A retried request with the
 * same scan ID returns the stored result, so a scanner can safely retry after a timeout without
 * being told its own successful redemption was {@code ALREADY_USED}.
 */
@Service
public class TicketValidationService {

  /** Longest accepted value for any ID field. */
  public static final int MAX_ID_LENGTH = 64;

  /** Default number of scans returned by the scanner activity endpoint. */
  public static final int DEFAULT_ACTIVITY_LIMIT = 50;

  /** Largest number of scans the scanner activity endpoint returns. */
  public static final int MAX_ACTIVITY_LIMIT = 500;

  private final TicketRepository ticketRepository;
  private final TicketScanRepository scanRepository;
  private final GateRepository gateRepository;
  private final AdmissionPolicy admissionPolicy;
  private final Clock clock;

  /**
   * Creates the service.
   *
   * @param ticketRepository issued tickets
   * @param scanRepository scan log
   * @param gateRepository venue gates
   * @param admissionPolicy entry window around each event's start time
   * @param clock source of the current time
   */
  public TicketValidationService(
      TicketRepository ticketRepository,
      TicketScanRepository scanRepository,
      GateRepository gateRepository,
      AdmissionPolicy admissionPolicy,
      Clock clock) {
    this.ticketRepository = ticketRepository;
    this.scanRepository = scanRepository;
    this.gateRepository = gateRepository;
    this.admissionPolicy = admissionPolicy;
    this.clock = clock;
  }

  /**
   * Validates a scanned ticket and, in REDEEM mode, marks a valid ticket used.
   *
   * <p>The ticket row is locked for the whole transaction, so when two scanners redeem the same
   * ticket at once, exactly one gets {@code ADMIT} and the other gets {@code ALREADY_USED}.
   *
   * @param request scan details sent by the scanner
   * @return the result, which is stored and replayed for retries with the same scan ID
   * @throws IllegalArgumentException if a field is missing or invalid
   * @throws ScanConflictException if the scan ID was already used for a different scan
   */
  @Transactional
  public TicketValidationResponse validateTicket(TicketValidationRequest request) {
    ParsedScan scan = ParsedScan.from(request);
    // Lock the ticket first so concurrent retries of one scan ID are also serialized.
    Optional<TicketEntity> ticket = ticketRepository.findByIdForUpdate(scan.ticketId());

    Optional<TicketScanEntity> previous = scanRepository.findById(scan.scanId());
    if (previous.isPresent()) {
      return replay(previous.get(), scan);
    }

    OffsetDateTime now = OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    ValidationResult result = evaluate(scan, ticket.orElse(null), now);

    OffsetDateTime redemptionTime = null;
    String redemptionGate = null;
    if (result == ValidationResult.ADMIT) {
      TicketEntity admitted = ticket.orElseThrow();
      admitted.redeem(now, scan.gateId(), scan.scannerId());
      ticketRepository.save(admitted);
      redemptionTime = now;
      redemptionGate = scan.gateId();
    } else if (result == ValidationResult.ALREADY_USED) {
      TicketEntity used = ticket.orElseThrow();
      redemptionTime = used.getRedeemedAt();
      redemptionGate = used.getRedeemedGateId();
    }

    TicketScanEntity record =
        new TicketScanEntity(
            scan.scanId(),
            scan.ticketId(),
            scan.eventId(),
            scan.reservationId(),
            scan.scannerId(),
            scan.gateId(),
            scan.mode().name(),
            result.name(),
            scan.clientTimestamp(),
            now,
            redemptionTime,
            redemptionGate);
    try {
      scanRepository.saveAndFlush(record);
    } catch (DataIntegrityViolationException exception) {
      // Another request with the same new scan ID committed first; roll this one back.
      throw new ScanConflictException(
          scan.scanId(), "scanId is already being processed; retry the request", exception);
    }
    return toResponse(record, false);
  }

  /**
   * Runs the validation checks in order and returns the first failing result, or the success
   * result for the scan's mode.
   */
  private ValidationResult evaluate(ParsedScan scan, TicketEntity ticket, OffsetDateTime now) {
    if (ticket == null) {
      return ValidationResult.NOT_FOUND;
    }
    if (!ticket.getEvent().getEventId().equals(scan.eventId())) {
      return ValidationResult.WRONG_EVENT;
    }
    if (scan.reservationId() != null
        && !ticket.getReservation().getReservationId().equals(scan.reservationId())) {
      return ValidationResult.WRONG_RESERVATION;
    }
    if (ticket.getStatus() == TicketStatus.CANCELLED
        || ticket.getReservation().getStatus() != ReservationStatus.CONFIRMED) {
      return ValidationResult.CANCELLED;
    }
    if (ticket.getStatus() == TicketStatus.REDEEMED) {
      return ValidationResult.ALREADY_USED;
    }
    if (scan.gateId() != null
        && !gateRepository.existsByGateIdAndVenueVenueId(
            scan.gateId(), ticket.getEvent().getVenue().getVenueId())) {
      return ValidationResult.WRONG_GATE;
    }
    Optional<ValidationResult> windowResult =
        admissionPolicy.check(ticket.getEvent().getStartTime(), now);
    if (windowResult.isPresent()) {
      return windowResult.get();
    }
    return scan.mode() == ScanMode.REDEEM ? ValidationResult.ADMIT : ValidationResult.VALID;
  }

  /** Returns the stored result for a retried scan, or rejects a reused scan ID. */
  private TicketValidationResponse replay(TicketScanEntity previous, ParsedScan scan) {
    boolean sameScan =
        previous.getTicketId().equals(scan.ticketId())
            && previous.getEventId().equals(scan.eventId())
            && previous.getScannerId().equals(scan.scannerId())
            && previous.getMode().equals(scan.mode().name())
            && Objects.equals(previous.getGateId(), scan.gateId())
            && Objects.equals(previous.getReservationId(), scan.reservationId());
    if (!sameScan) {
      throw new ScanConflictException(
          scan.scanId(), "scanId was already used for a different scan; generate a new scanId");
    }
    return toResponse(previous, true);
  }

  /** Converts a stored scan into the API response. */
  private static TicketValidationResponse toResponse(TicketScanEntity scan, boolean replayed) {
    boolean admitted = ValidationResult.ADMIT.name().equals(scan.getResult());
    boolean alreadyUsed = ValidationResult.ALREADY_USED.name().equals(scan.getResult());
    return new TicketValidationResponse(
        scan.getResult(),
        scan.getTicketId(),
        scan.getEventId(),
        scan.getMode(),
        scan.getScanId(),
        scan.getScannerId(),
        admitted || alreadyUsed ? scan.getRedemptionGate() : null,
        admitted ? scan.getRedemptionTime() : null,
        alreadyUsed ? scan.getRedemptionTime() : null,
        scan.getServerTime(),
        replayed);
  }

  /**
   * Returns what one scanner instance has sent to the service: totals per result and its most
   * recent scans. Gate scanner clients use this to reconcile their local tallies at the end of a
   * shift.
   *
   * @param scannerId scanner instance ID (required)
   * @param eventId optional event filter
   * @param limit maximum number of scans to list, from 1 to {@value #MAX_ACTIVITY_LIMIT}
   * @return the scanner's activity, which is empty for a scanner that has sent no scans
   * @throws IllegalArgumentException if an argument is invalid
   */
  @Transactional(readOnly = true)
  public ScannerActivityResponse getScannerActivity(String scannerId, String eventId, int limit) {
    String scanner = requireId(scannerId, "scannerId");
    String event = optionalId(eventId, "eventId");
    if (limit < 1 || limit > MAX_ACTIVITY_LIMIT) {
      throw new IllegalArgumentException(
          "limit must be between 1 and " + MAX_ACTIVITY_LIMIT + ", but was: " + limit);
    }

    PageRequest page = PageRequest.of(0, limit);
    List<TicketScanEntity> scans;
    List<Object[]> counts;
    if (event == null) {
      scans = scanRepository.findByScannerIdOrderByServerTimeDescScanIdAsc(scanner, page);
      counts = scanRepository.countResultsByScanner(scanner);
    } else {
      scans =
          scanRepository.findByScannerIdAndEventIdOrderByServerTimeDescScanIdAsc(
              scanner, event, page);
      counts = scanRepository.countResultsByScannerAndEvent(scanner, event);
    }

    Map<String, Long> resultCounts = new TreeMap<>();
    long total = 0;
    for (Object[] row : counts) {
      long count = ((Number) row[1]).longValue();
      resultCounts.put((String) row[0], count);
      total += count;
    }

    List<ScanSummary> summaries =
        scans.stream()
            .map(
                s ->
                    new ScanSummary(
                        s.getScanId(),
                        s.getTicketId(),
                        s.getEventId(),
                        s.getGateId(),
                        s.getMode(),
                        s.getResult(),
                        s.getClientTimestamp(),
                        s.getServerTime()))
            .toList();
    return new ScannerActivityResponse(scanner, event, total, resultCounts, summaries);
  }

  /** Returns a trimmed required ID, or throws if it is missing or too long. */
  static String requireId(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " is required");
    }
    return checkLength(value.trim(), field);
  }

  /** Returns a trimmed optional ID, {@code null} if it is missing or blank. */
  static String optionalId(String value, String field) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return checkLength(value.trim(), field);
  }

  private static String checkLength(String value, String field) {
    if (value.length() > MAX_ID_LENGTH) {
      throw new IllegalArgumentException(
          field + " must be at most " + MAX_ID_LENGTH + " characters");
    }
    return value;
  }

  /** Parses an optional ISO-8601 date-time with offset, such as 2026-10-04T19:44:20.887Z. */
  static OffsetDateTime parseTimestamp(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return OffsetDateTime.parse(value.trim());
    } catch (DateTimeParseException exception) {
      throw new IllegalArgumentException(
          "clientTimestamp must be an ISO-8601 date-time with offset, such as"
              + " 2026-10-04T19:44:20.887Z",
          exception);
    }
  }

  /** A validated, trimmed scan request. */
  private record ParsedScan(
      String ticketId,
      String eventId,
      String reservationId,
      String scannerId,
      String scanId,
      ScanMode mode,
      OffsetDateTime clientTimestamp,
      String gateId) {

    static ParsedScan from(TicketValidationRequest request) {
      if (request == null) {
        throw new IllegalArgumentException("Request body is required");
      }
      return new ParsedScan(
          requireId(request.ticketId(), "ticketId"),
          requireId(request.eventId(), "eventId"),
          optionalId(request.reservationId(), "reservationId"),
          requireId(request.scannerId(), "scannerId"),
          requireId(request.scanId(), "scanId"),
          ScanMode.parse(request.mode()),
          parseTimestamp(request.clientTimestamp()),
          optionalId(request.gateId(), "gateId"));
    }
  }
}
