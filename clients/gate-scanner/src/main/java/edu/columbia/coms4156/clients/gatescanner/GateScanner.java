/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The scanning logic for one entrance. For each barcode read it:
 *
 * <ol>
 *   <li>ignores a repeat read of the same ticket within the debounce window (a barcode reader
 *       often reads a ticket twice), reusing the last answer instead of calling the service;
 *   <li>sends the scan with a new scan ID, retrying with the same ID if the network fails;
 *   <li>shows green, red, or amber on the turnstile;
 *   <li>logs the scan in the local journal and keeps a tally for this shift.
 * </ol>
 *
 * <p>If the service cannot be reached, the gate fails closed (amber: staff check by hand) and the
 * scan is logged as PENDING so {@link #flushPending()} can send it later with its original scan
 * ID.
 */
public class GateScanner {

  private final ValidationApi api;
  private final Turnstile turnstile;
  private final ScanJournal journal;
  private final String eventId;
  private final String scannerId;
  private final String gateId;
  private final String mode;
  private final Duration debounce;
  private final Clock clock;
  private final Map<String, Long> tally = new TreeMap<>();

  private String lastTicket;
  private Instant lastScanAt = Instant.MIN;
  private ScanResult lastResult;

  /**
   * Creates the scanner.
   *
   * @param api service client
   * @param turnstile entrance hardware
   * @param journal local scan log
   * @param config where and how this scanner scans
   * @param clock time source for debouncing
   */
  public GateScanner(
      ValidationApi api, Turnstile turnstile, ScanJournal journal, Config config, Clock clock) {
    this.api = api;
    this.turnstile = turnstile;
    this.journal = journal;
    this.eventId = config.eventId();
    this.scannerId = config.scannerId();
    this.gateId = config.gateId();
    this.mode = config.mode();
    this.debounce = config.debounce();
    this.clock = clock;
  }

  /**
   * Handles one barcode read.
   *
   * @param rawTicketId text read from the barcode
   * @return the signal shown
   */
  public Signal scan(String rawTicketId) {
    String ticketId = rawTicketId == null ? "" : rawTicketId.trim();
    if (ticketId.isEmpty()) {
      return null;
    }
    Instant now = clock.instant();
    if (ticketId.equals(lastTicket)
        && lastResult != null
        && Duration.between(lastScanAt, now).compareTo(debounce) < 0) {
      Signal signal = ResultPolicy.signalFor(lastResult.result());
      turnstile.signal(signal, ResultPolicy.messageFor(lastResult) + " (double read ignored)");
      return signal;
    }

    String scanId = scannerId + "-" + UUID.randomUUID();
    try {
      ScanResult result = send(ticketId, scanId);
      lastTicket = ticketId;
      lastScanAt = now;
      lastResult = result;
      return show(result, scanId);
    } catch (ServiceUnavailableException exception) {
      journal.record(scanId, ticketId, mode, ScanJournal.PENDING);
      tally.merge(ScanJournal.PENDING, 1L, Long::sum);
      turnstile.signal(Signal.AMBER_SEE_STAFF,
          ticketId + ": service unreachable, check ticket by hand (queued)");
      return Signal.AMBER_SEE_STAFF;
    } catch (RejectedRequestException exception) {
      tally.merge("REJECTED_REQUEST", 1L, Long::sum);
      turnstile.signal(Signal.RED_REJECT, ticketId + ": unreadable ticket ("
          + exception.getMessage() + ")");
      return Signal.RED_REJECT;
    }
  }

  /**
   * Sends every PENDING scan again with its original scan ID.
   *
   * @return the number of scans that reached the service
   */
  public int flushPending() {
    int sent = 0;
    for (ScanJournal.Entry entry : journal.latest()) {
      if (!ScanJournal.PENDING.equals(entry.result())) {
        continue;
      }
      try {
        ScanResult result =
            api.validate(new ValidationApi.Scan(
                entry.ticketId(), eventId, scannerId, entry.scanId(), entry.mode(), gateId));
        journal.record(entry.scanId(), entry.ticketId(), entry.mode(), result.result());
        turnstile.signal(ResultPolicy.signalFor(result.result()),
            "[late] " + ResultPolicy.messageFor(result));
        sent++;
      } catch (ServiceUnavailableException exception) {
        return sent;
      }
    }
    return sent;
  }

  private ScanResult send(String ticketId, String scanId) {
    return api.validate(
        new ValidationApi.Scan(ticketId, eventId, scannerId, scanId, mode, gateId));
  }

  private Signal show(ScanResult result, String scanId) {
    journal.record(scanId, result.ticketId(), mode, result.result());
    tally.merge(result.result(), 1L, Long::sum);
    Signal signal = ResultPolicy.signalFor(result.result());
    turnstile.signal(signal, ResultPolicy.messageFor(result));
    return signal;
  }

  /** Returns this run's count of results. */
  public Map<String, Long> getTally() {
    return Map.copyOf(tally);
  }

  /**
   * Scanner settings.
   *
   * @param eventId event this gate admits
   * @param scannerId this scanner instance's ID
   * @param gateId gate the scanner stands at, or {@code null}
   * @param mode REDEEM or VERIFY
   * @param debounce how long a repeat read of one ticket is ignored
   */
  public record Config(
      String eventId, String scannerId, String gateId, String mode, Duration debounce) {}
}
