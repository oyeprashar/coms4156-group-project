/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Tests of the gate scanner's own logic against a stub service. */
class GateScannerTest {

  @TempDir Path dataDir;

  private StubService service;
  private final List<String> signals = new ArrayList<>();
  private final AtomicReference<Instant> now =
      new AtomicReference<>(Instant.parse("2026-12-01T18:00:00Z"));

  @BeforeEach
  void setUp() {
    service = new StubService();
  }

  @AfterEach
  void tearDown() {
    service.close();
  }

  private GateScanner scanner(String url) {
    Clock clock = new Clock() {
      @Override
      public ZoneOffset getZone() {
        return ZoneOffset.UTC;
      }

      @Override
      public Clock withZone(java.time.ZoneId zone) {
        return this;
      }

      @Override
      public Instant instant() {
        return now.get();
      }
    };
    return new GateScanner(
        new ValidationApi(url, "scanner-test", 2, 1),
        (signal, message) -> signals.add(signal + " " + message),
        new ScanJournal(dataDir, "evt_1"),
        new GateScanner.Config("evt_1", "scanner-test", "gate-1", "REDEEM", Duration.ofSeconds(3)),
        clock);
  }

  private void respond(String result) {
    service.on("POST /v1/validate-ticket", r -> new StubService.Reply(200,
        "{\"result\":\"" + result + "\",\"ticketId\":\"t1\",\"gate\":\"gate-1\"}"));
  }

  @ParameterizedTest
  @CsvSource({
    "ADMIT, GREEN_OPEN", "VALID, GREEN_INFO", "ALREADY_USED, RED_REJECT",
    "NOT_FOUND, RED_REJECT", "WRONG_GATE, RED_REJECT", "SOME_FUTURE_CODE, RED_REJECT"
  })
  void mapsResultsToSignalsFailingClosed(String result, Signal expected) {
    respond(result);

    assertEquals(expected, scanner(service.url()).scan("t1"));
  }

  @Test
  void doubleReadWithinWindowDoesNotCallServiceAgain() {
    respond("ADMIT");
    GateScanner scanner = scanner(service.url());

    scanner.scan("t1");
    now.set(now.get().plusSeconds(2));
    Signal repeat = scanner.scan("t1");
    now.set(now.get().plusSeconds(2));
    scanner.scan("t1");

    assertEquals(Signal.GREEN_OPEN, repeat);
    assertEquals(2, service.requests().size());
    assertTrue(signals.get(1).contains("double read ignored"));
  }

  @Test
  void serverErrorIsRetriedWithSameScanId() {
    AtomicInteger calls = new AtomicInteger();
    service.on("POST /v1/validate-ticket", r -> calls.incrementAndGet() == 1
        ? new StubService.Reply(502, "{}")
        : new StubService.Reply(200, "{\"result\":\"ADMIT\",\"ticketId\":\"t1\"}"));

    assertEquals(Signal.GREEN_OPEN, scanner(service.url()).scan("t1"));
    List<String> bodies =
        service.requests().stream().map(StubService.Request::body).toList();
    assertEquals(2, bodies.size());
    assertEquals(scanId(bodies.get(0)), scanId(bodies.get(1)));
    assertEquals("scanner-test", service.requests().get(0).clientId());
  }

  private static String scanId(String body) {
    int start = body.indexOf("\"scanId\":\"") + 10;
    return body.substring(start, body.indexOf('"', start));
  }

  @Test
  void unreachableServiceFailsClosedAndQueuesScanForFlush() {
    String url = service.url();
    service.close();
    GateScanner offline = scanner(url);

    assertEquals(Signal.AMBER_SEE_STAFF, offline.scan("t1"));
    assertEquals(Map.of("PENDING", 1L), new ScanJournal(dataDir, "evt_1").counts());

    try (StubService back = new StubService()) {
      back.on("POST /v1/validate-ticket", r -> new StubService.Reply(200,
          "{\"result\":\"ADMIT\",\"ticketId\":\"t1\"}"));
      assertEquals(1, scanner(back.url()).flushPending());
      assertEquals(Map.of("ADMIT", 1L), new ScanJournal(dataDir, "evt_1").counts());
    }
  }

  @Test
  void rejectedRequestShowsRedWithoutRetry() {
    service.on("POST /v1/validate-ticket", r -> new StubService.Reply(400,
        "{\"error\":\"INVALID_REQUEST\",\"message\":\"ticketId must be at most 64 characters\"}"));

    assertEquals(Signal.RED_REJECT, scanner(service.url()).scan("x".repeat(80)));
    assertEquals(1, service.requests().size());
  }

  @Test
  void blankReadsAreIgnored() {
    assertEquals(null, scanner(service.url()).scan("   "));
    assertTrue(service.requests().isEmpty());
  }

  @Test
  void alreadyUsedMessageShowsWhereAndWhen() {
    String message = ResultPolicy.messageFor(
        new ScanResult("ALREADY_USED", "t1", "s", "gate-2", "2026-12-01T17:00:00Z", true));

    assertEquals("t1 already used at gate-2 at 2026-12-01T17:00:00Z (retry)", message);
  }
}
