/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import edu.columbia.coms4156.ticketing.entity.TicketScanEntity;
import edu.columbia.coms4156.ticketing.pojo.ScannerActivityResponse;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationRequest;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationResponse;
import edu.columbia.coms4156.ticketing.repository.GateRepository;
import edu.columbia.coms4156.ticketing.repository.TicketRepository;
import edu.columbia.coms4156.ticketing.repository.TicketScanRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;

/**
 * Unit tests for {@link TicketValidationService} input handling and the scanner activity query,
 * with all repositories replaced by Mockito mocks and a fixed clock. Decision logic is covered by
 * the shared {@link TicketValidationScenarios}. Partition IDs (U-VAL-*, U-ACT-*) refer to
 * docs/TESTING.md.
 */
@ExtendWith(MockitoExtension.class)
class TicketValidationServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-01T18:00:00Z");
  private static final String ID_64 = "x".repeat(TicketValidationService.MAX_ID_LENGTH);
  private static final String ID_65 = "x".repeat(TicketValidationService.MAX_ID_LENGTH + 1);

  @Mock private TicketRepository ticketRepository;
  @Mock private TicketScanRepository scanRepository;
  @Mock private GateRepository gateRepository;

  private TicketValidationService service;

  @BeforeEach
  void setUp() {
    service =
        new TicketValidationService(
            ticketRepository,
            scanRepository,
            gateRepository,
            new AdmissionPolicy(Duration.ofHours(24), Duration.ofHours(12)),
            Clock.fixed(NOW, ZoneOffset.UTC));
  }

  private static TicketValidationRequest valid() {
    return new TicketValidationRequest(
        "tkt_1", "evt_1", null, "scanner-1", "scan-1", "REDEEM", null, null);
  }

  /** Copies the valid request with one field changed. */
  private static TicketValidationRequest with(
      String field, UnaryOperator<String> change) {
    TicketValidationRequest r = valid();
    return new TicketValidationRequest(
        "ticketId".equals(field) ? change.apply(r.ticketId()) : r.ticketId(),
        "eventId".equals(field) ? change.apply(r.eventId()) : r.eventId(),
        "reservationId".equals(field) ? change.apply(r.reservationId()) : r.reservationId(),
        "scannerId".equals(field) ? change.apply(r.scannerId()) : r.scannerId(),
        "scanId".equals(field) ? change.apply(r.scanId()) : r.scanId(),
        "mode".equals(field) ? change.apply(r.mode()) : r.mode(),
        "clientTimestamp".equals(field) ? change.apply(r.clientTimestamp()) : r.clientTimestamp(),
        "gateId".equals(field) ? change.apply(r.gateId()) : r.gateId());
  }

  /** Runs a request for an unknown ticket and returns the stored scan record. */
  private TicketScanEntity processAndCapture(TicketValidationRequest request) {
    when(ticketRepository.findByIdForUpdate(anyString())).thenReturn(Optional.empty());
    when(scanRepository.findById(anyString())).thenReturn(Optional.empty());
    service.validateTicket(request);
    ArgumentCaptor<TicketScanEntity> captor = ArgumentCaptor.forClass(TicketScanEntity.class);
    verify(scanRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  @Nested
  class RequestValidation {

    // U-VAL-1: missing body.
    @Test
    void rejectsNullRequest() {
      assertThrows(IllegalArgumentException.class, () -> service.validateTicket(null));
      verifyNoInteractions(ticketRepository, scanRepository, gateRepository);
    }

    // U-VAL-2..5: each required ID is missing (null, empty, blank).
    @ParameterizedTest
    @ValueSource(strings = {"ticketId", "eventId", "scannerId", "scanId"})
    void rejectsMissingRequiredIds(String field) {
      for (String missing : new String[] {null, "", "   "}) {
        IllegalArgumentException exception =
            assertThrows(
                IllegalArgumentException.class,
                () -> service.validateTicket(with(field, v -> missing)));
        assertEquals(field + " is required", exception.getMessage());
      }
      verifyNoInteractions(ticketRepository, scanRepository);
    }

    // Boundary above the maximum length (65 characters) for every ID field.
    @ParameterizedTest
    @ValueSource(
        strings = {"ticketId", "eventId", "scannerId", "scanId", "reservationId", "gateId"})
    void rejectsIdsLongerThan64Characters(String field) {
      IllegalArgumentException exception =
          assertThrows(
              IllegalArgumentException.class,
              () -> service.validateTicket(with(field, v -> ID_65)));
      assertEquals(field + " must be at most 64 characters", exception.getMessage());
    }

    // Boundaries at the limits: 1 and 64 characters are accepted.
    @Test
    void acceptsIdsOfOneAndSixtyFourCharacters() {
      TicketScanEntity stored =
          processAndCapture(
              new TicketValidationRequest(
                  "t", ID_64, ID_64, "s", ID_64, "VERIFY", null, ID_64));

      assertEquals("t", stored.getTicketId());
      assertEquals(ID_64, stored.getEventId());
      assertEquals(ID_64, stored.getScanId());
    }

    // Valid partition: surrounding spaces are trimmed before lookup and storage.
    @Test
    void trimsIds() {
      TicketScanEntity stored = processAndCapture(with("ticketId", v -> "  tkt_1  "));

      verify(ticketRepository).findByIdForUpdate("tkt_1");
      assertEquals("tkt_1", stored.getTicketId());
    }

    // Optional IDs: null, empty, and blank are all treated as absent.
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void treatsBlankOptionalIdsAsAbsent(String value) {
      TicketScanEntity stored =
          processAndCapture(
              new TicketValidationRequest(
                  "tkt_1", "evt_1", value, "scanner-1", "scan-1", "VERIFY", null, value));

      assertNull(stored.getReservationId());
      assertNull(stored.getGateId());
    }

    // Invalid partition for mode reaches the service as a 400 error.
    @Test
    void rejectsUnknownMode() {
      assertThrows(
          IllegalArgumentException.class,
          () -> service.validateTicket(with("mode", v -> "SCAN")));
    }

    // Valid clientTimestamp partitions: UTC, explicit offset, and absent.
    @Test
    void storesValidClientTimestamps() {
      TicketScanEntity utc =
          processAndCapture(with("clientTimestamp", v -> "2026-10-04T19:44:20.887Z"));
      assertEquals(OffsetDateTime.parse("2026-10-04T19:44:20.887Z"), utc.getClientTimestamp());
    }

    @Test
    void storesClientTimestampWithOffset() {
      TicketScanEntity offset =
          processAndCapture(with("clientTimestamp", v -> "2026-10-04T15:44:20-04:00"));
      assertEquals(
          OffsetDateTime.parse("2026-10-04T15:44:20-04:00"), offset.getClientTimestamp());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void acceptsMissingClientTimestamp(String value) {
      assertNull(processAndCapture(with("clientTimestamp", v -> value)).getClientTimestamp());
    }

    // Invalid clientTimestamp partitions: no offset, date only, not a date.
    @ParameterizedTest
    @ValueSource(strings = {"2026-10-04T19:44:20", "2026-10-04", "yesterday", "1730000000"})
    void rejectsMalformedClientTimestamps(String value) {
      IllegalArgumentException exception =
          assertThrows(
              IllegalArgumentException.class,
              () -> service.validateTicket(with("clientTimestamp", v -> value)));
      assertTrue(exception.getMessage().startsWith("clientTimestamp must be"));
    }

    // Server time comes from the injected clock, not the client's timestamp.
    @Test
    void usesServerClockForServerTime() {
      TicketScanEntity stored =
          processAndCapture(with("clientTimestamp", v -> "2020-01-01T00:00:00Z"));

      assertEquals(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC), stored.getServerTime());
    }
  }

  @Nested
  class ScanIdConflicts {

    // A database unique-key failure (two new scans with one ID at once) becomes a 409.
    @Test
    void concurrentInsertOfSameScanIdIsConflict() {
      DataIntegrityViolationException duplicate = new DataIntegrityViolationException("dup");
      when(ticketRepository.findByIdForUpdate("tkt_1")).thenReturn(Optional.empty());
      when(scanRepository.findById("scan-1")).thenReturn(Optional.empty());
      when(scanRepository.saveAndFlush(any())).thenThrow(duplicate);

      ScanConflictException exception =
          assertThrows(ScanConflictException.class, () -> service.validateTicket(valid()));

      assertEquals("scan-1", exception.getScanId());
      assertSame(duplicate, exception.getCause());
    }

    // Each field that must match for a replay: a change in any of them is a conflict.
    @ParameterizedTest
    @ValueSource(
        strings = {"ticketId", "eventId", "scannerId", "mode", "gateId", "reservationId"})
    void replayWithChangedFieldConflicts(String field) {
      TicketScanEntity previous =
          new TicketScanEntity(
              "scan-1", "tkt_1", "evt_1", null, "scanner-1", null, "REDEEM", "NOT_FOUND", null,
              OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC), null, null);
      when(scanRepository.findById("scan-1")).thenReturn(Optional.of(previous));

      TicketValidationRequest changed =
          "mode".equals(field)
              ? with(field, v -> "VERIFY")
              : with(field, v -> "changed");

      assertThrows(ScanConflictException.class, () -> service.validateTicket(changed));
      verify(scanRepository, never()).saveAndFlush(any());
    }

    // A replay of a NOT_FOUND scan returns the stored result without new writes.
    @Test
    void identicalReplayReturnsStoredResult() {
      TicketScanEntity previous =
          new TicketScanEntity(
              "scan-1", "tkt_1", "evt_1", null, "scanner-1", null, "REDEEM", "NOT_FOUND", null,
              OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC), null, null);
      when(scanRepository.findById("scan-1")).thenReturn(Optional.of(previous));

      TicketValidationResponse response = service.validateTicket(valid());

      assertEquals("NOT_FOUND", response.result());
      assertTrue(response.replayed());
      verify(scanRepository, never()).saveAndFlush(any());
    }
  }

  @Nested
  class ScannerActivity {

    // U-ACT-1: limit boundaries 0 and 501 are rejected; 1 and 500 are accepted.
    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 501, Integer.MAX_VALUE})
    void rejectsLimitsOutsideOneTo500(int limit) {
      assertThrows(
          IllegalArgumentException.class, () -> service.getScannerActivity("s", null, limit));
      verifyNoInteractions(scanRepository);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 50, 500})
    void acceptsLimitsFromOneTo500(int limit) {
      when(scanRepository.findByScannerIdOrderByServerTimeDescScanIdAsc(eq("s"), any()))
          .thenReturn(List.of());
      when(scanRepository.countResultsByScanner("s")).thenReturn(List.of());

      service.getScannerActivity("s", null, limit);

      ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
      verify(scanRepository).findByScannerIdOrderByServerTimeDescScanIdAsc(eq("s"), page.capture());
      assertEquals(limit, page.getValue().getPageSize());
    }

    // U-ACT-2: scanner ID missing or too long.
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void rejectsMissingScannerId(String scannerId) {
      assertThrows(
          IllegalArgumentException.class, () -> service.getScannerActivity(scannerId, null, 10));
    }

    @Test
    void rejectsLongScannerAndEventIds() {
      assertThrows(
          IllegalArgumentException.class, () -> service.getScannerActivity(ID_65, null, 10));
      assertThrows(
          IllegalArgumentException.class, () -> service.getScannerActivity("s", ID_65, 10));
    }

    // U-ACT-3: blank event filter means no filter; counts are summed into the total.
    @Test
    void unfilteredActivityAggregatesCounts() {
      TicketScanEntity scan =
          new TicketScanEntity(
              "scan-1", "tkt_1", "evt_1", null, "s", "gate-1", "REDEEM", "ADMIT",
              OffsetDateTime.parse("2026-12-01T17:59:59Z"),
              OffsetDateTime.parse("2026-12-01T18:00:00Z"), null, null);
      when(scanRepository.findByScannerIdOrderByServerTimeDescScanIdAsc(eq("s"), any()))
          .thenReturn(List.of(scan));
      when(scanRepository.countResultsByScanner("s"))
          .thenReturn(
              List.<Object[]>of(new Object[] {"ADMIT", 3L}, new Object[] {"NOT_FOUND", 2L}));

      ScannerActivityResponse response = service.getScannerActivity(" s ", "  ", 10);

      assertEquals("s", response.scannerId());
      assertNull(response.eventId());
      assertEquals(5, response.totalScans());
      assertEquals(3L, response.resultCounts().get("ADMIT"));
      assertEquals(1, response.scans().size());
      assertEquals("gate-1", response.scans().get(0).gateId());
      assertEquals("ADMIT", response.scans().get(0).result());
    }

    // U-ACT-4: event filter uses the event-specific queries.
    @Test
    void filteredActivityUsesEventQueries() {
      when(scanRepository.findByScannerIdAndEventIdOrderByServerTimeDescScanIdAsc(
              eq("s"), eq("evt_1"), any()))
          .thenReturn(List.of());
      when(scanRepository.countResultsByScannerAndEvent("s", "evt_1"))
          .thenReturn(List.<Object[]>of(new Object[] {"VALID", 1}));

      ScannerActivityResponse response = service.getScannerActivity("s", "evt_1", 10);

      assertEquals("evt_1", response.eventId());
      assertEquals(1, response.totalScans());
      verify(scanRepository, never()).countResultsByScanner(anyString());
    }

    // An unknown scanner has an empty activity log rather than an error.
    @Test
    void unknownScannerHasNoActivity() {
      when(scanRepository.findByScannerIdOrderByServerTimeDescScanIdAsc(eq("new"), any()))
          .thenReturn(List.of());
      when(scanRepository.countResultsByScanner("new")).thenReturn(List.of());

      ScannerActivityResponse response = service.getScannerActivity("new", null, 10);

      assertEquals(0, response.totalScans());
      assertTrue(response.resultCounts().isEmpty());
      assertTrue(response.scans().isEmpty());
    }
  }

  // The static timestamp parser keeps the original parse error as the cause.
  @Test
  void timestampParseErrorKeepsCause() {
    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class, () -> TicketValidationService.parseTimestamp("x"));
    assertInstanceOf(java.time.format.DateTimeParseException.class, exception.getCause());
  }
}
