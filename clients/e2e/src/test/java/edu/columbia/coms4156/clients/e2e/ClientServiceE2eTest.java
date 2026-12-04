/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import edu.columbia.coms4156.clients.gatescanner.GateScannerApp;
import edu.columbia.coms4156.clients.storefront.StorefrontApp;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;

/**
 * End-to-end tests: the storefront and gate scanner client programs, run through their real
 * command-line entry points, against a running ticketing service (local or in the cloud) seeded
 * with {@code db/seed.sql}. Each test matches a row of the manual checklist in
 * docs/E2E_CHECKLIST.md (E2E-01 to E2E-12), which lists the same inputs and expected outcomes.
 *
 * <p>Set the service URL with {@code -Pe2e.baseUrl=...} or {@code TICKETING_BASE_URL}; without
 * it, these tests are skipped. Every run uses fresh customer, scanner, and data directory IDs, so
 * the suite can be re-run against the same database.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ClientServiceE2eTest {

  /** Seeded event starting two hours after seeding, so its tickets can be redeemed now. */
  private static final String GATE_EVENT = "evt_gate_demo";
  private static final String GATE = "gate-msg-north";
  private static final String OTHER_VENUE_GATE = "gate-uc-east";
  private static final String CARD = "4242424242424242";
  private static final String DECLINED_CARD = "4000000000000002";
  private static final Pattern TICKET = Pattern.compile("TICKET (\\S+)");
  private static final Pattern ORDER = Pattern.compile("ORDER (\\S+) (\\S+)");

  @TempDir Path tempDir;

  private String baseUrl;
  private String run;

  @BeforeEach
  void setUp() {
    baseUrl = System.getProperty("e2e.baseUrl", "");
    assumeFalse(baseUrl.isBlank(), "Set -Pe2e.baseUrl or TICKETING_BASE_URL to run E2E tests");
    run = UUID.randomUUID().toString().substring(0, 8);
  }

  /** Output and exit code of one client run. */
  private record Result(int code, String out) {}

  private Result storefront(String instance, String... args) {
    List<String> all = new ArrayList<>(List.of(
        "--base-url", baseUrl, "--instance", "storefront-" + instance + "-" + run,
        "--data-dir", tempDir.resolve("storefront-" + instance).toString()));
    all.addAll(List.of(args));
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    int code = StorefrontApp.run(all.toArray(String[]::new),
        new PrintStream(bytes, true, StandardCharsets.UTF_8));
    return new Result(code, bytes.toString(StandardCharsets.UTF_8));
  }

  private Result scanner(String scannerId, String input, String... args) {
    List<String> all = new ArrayList<>(List.of(
        "--base-url", baseUrl, "--scanner-id", scannerId + "-" + run,
        "--data-dir", tempDir.resolve("scanners").toString()));
    all.addAll(List.of(args));
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    int code = GateScannerApp.run(all.toArray(String[]::new),
        new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)),
        new PrintStream(bytes, true, StandardCharsets.UTF_8));
    return new Result(code, bytes.toString(StandardCharsets.UTF_8));
  }

  private static List<String> tickets(String out) {
    List<String> tickets = new ArrayList<>();
    Matcher matcher = TICKET.matcher(out);
    while (matcher.find()) {
      tickets.add(matcher.group(1));
    }
    return tickets;
  }

  private static String orderId(String out) {
    Matcher matcher = ORDER.matcher(out);
    assertTrue(matcher.find(), out);
    return matcher.group(1);
  }

  private List<String> buyGateTickets(String instance, int quantity) {
    Result buy = storefront(instance, "buy", "--event", GATE_EVENT, "--qty",
        String.valueOf(quantity), "--customer", "cust-" + instance + "-" + run, "--card", CARD);
    assertEquals(0, buy.code(), buy.out());
    assertTrue(buy.out().contains("CONFIRMED"), buy.out());
    return tickets(buy.out());
  }

  /** Reads the LEFT column (the first all-digit field) of an event's search output row. */
  private static int available(String searchOut, String eventId) {
    for (String line : searchOut.split("\\R")) {
      if (line.startsWith(eventId + " ")) {
        for (String column : line.split("\\s+")) {
          if (column.matches("\\d+")) {
            return Integer.parseInt(column);
          }
        }
      }
    }
    throw new AssertionError(eventId + " not in search output:\n" + searchOut);
  }

  // E2E-01: search lists seeded upcoming events, including the gate demo event.
  @Test
  @Order(1)
  void storefrontSearchListsSeededEvents() {
    Result all = storefront("a", "search");
    Result filtered = storefront("a", "search", "--city", "Chicago", "--category", "sports");

    assertEquals(0, all.code(), all.out());
    assertTrue(all.out().contains(GATE_EVENT), all.out());
    assertTrue(all.out().contains("evt_001"), all.out());
    assertTrue(filtered.out().contains("evt_005"), filtered.out());
    assertFalse(filtered.out().contains("evt_001"), filtered.out());
  }

  // E2E-02: buy = reserve + pay + confirm; tickets issued and availability drops.
  @Test
  @Order(2)
  void storefrontBuyIssuesTicketsAndReducesAvailability() {
    int before = available(storefront("a", "search", "--keyword", "Doors Open").out(), GATE_EVENT);

    List<String> tickets = buyGateTickets("a", 2);

    assertEquals(2, tickets.size());
    int after = available(storefront("a", "search", "--keyword", "Doors Open").out(), GATE_EVENT);
    assertEquals(before - 2, after);
  }

  // E2E-03: declined card releases the hold, so availability is unchanged.
  @Test
  @Order(3)
  void declinedPaymentReleasesHold() {
    int before = available(storefront("a", "search", "--keyword", "Doors Open").out(), GATE_EVENT);

    Result buy = storefront("a", "buy", "--event", GATE_EVENT, "--qty", "3",
        "--customer", "cust-decline-" + run, "--card", DECLINED_CARD);

    assertEquals(1, buy.code(), buy.out());
    assertTrue(buy.out().contains("PAYMENT_DECLINED"), buy.out());
    assertTrue(buy.out().contains("hold released"), buy.out());
    assertEquals(before,
        available(storefront("a", "search", "--keyword", "Doors Open").out(), GATE_EVENT));
  }

  // E2E-04: hold then cancel; a second storefront instance's customer cannot cancel it.
  @Test
  @Order(4)
  void holdAndCancelWithOwnershipAcrossInstances() {
    Result hold = storefront("a", "hold", "--event", "evt_001", "--qty", "2",
        "--customer", "cust-a-" + run);
    assertEquals(0, hold.code(), hold.out());
    assertTrue(hold.out().contains("HELD"), hold.out());

    // Another storefront instance tries to cancel the same reservation for its own customer.
    String reservationId = hold.out().split("reservation ")[1].split(" ")[0];
    Path otherBook = tempDir.resolve("storefront-b");
    String json = "[{\"orderId\":\"ord_steal\",\"reservationId\":\"" + reservationId
        + "\",\"eventId\":\"evt_001\",\"eventName\":\"x\",\"customerId\":\"cust-b-" + run
        + "\",\"quantity\":2,\"status\":\"HELD\",\"total\":1,\"ticketIds\":[]}]";
    try {
      Files.createDirectories(otherBook);
      Files.writeString(otherBook.resolve("orders.json"), json);
    } catch (java.io.IOException exception) {
      throw new java.io.UncheckedIOException(exception);
    }
    Result steal = storefront("b", "cancel", "--order", "ord_steal");
    assertEquals(1, steal.code(), steal.out());
    assertTrue(steal.out().contains("RESERVATION_NOT_OWNED"), steal.out());

    Result cancel = storefront("a", "cancel", "--order", orderId(hold.out()));
    assertEquals(0, cancel.code(), cancel.out());
    assertTrue(cancel.out().contains("CANCELLED"), cancel.out());
  }

  // E2E-05: best-price purchase picks the cheapest event within budget.
  @Test
  @Order(5)
  void bestPricePurchaseChoosesCheapestEvent() {
    Result best = storefront("a", "best", "--city", "Brooklyn", "--category", "comedy",
        "--qty", "1", "--budget", "40", "--customer", "cust-best-" + run, "--card", CARD);

    assertEquals(0, best.code(), best.out());
    // Brooklyn comedy: evt_007 (25.00) is cheaper than evt_004 (30.00) and evt_010 (35.00).
    assertTrue(best.out().contains("(evt_007)"), best.out());
    assertTrue(best.out().contains("total 26.50"), best.out());
  }

  // E2E-06: gate scanner admits each ticket once; a rescan is ALREADY_USED.
  @Test
  @Order(6)
  void scannerAdmitsThenRejectsReuse() {
    List<String> tickets = buyGateTickets("a", 2);

    Result shift = scanner("north", String.join("\n", tickets) + "\n",
        "--event", GATE_EVENT, "--gate", GATE);
    Result rescan = scanner("south", tickets.get(0) + "\n",
        "--event", GATE_EVENT, "--gate", "gate-msg-south");

    assertEquals(0, shift.code(), shift.out());
    assertEquals(2, countOf(shift.out(), "[GREEN ] OPEN"), shift.out());
    assertTrue(rescan.out().contains("already used at " + GATE), rescan.out());
  }

  // E2E-07: two scanner instances race for one ticket; exactly one opens the turnstile.
  @Test
  @Order(7)
  void twoScannerInstancesRace() {
    String ticket = buyGateTickets("a", 1).get(0);

    CompletableFuture<Result> north = CompletableFuture.supplyAsync(
        () -> scanner("race-north", ticket + "\n", "--event", GATE_EVENT, "--gate", GATE));
    CompletableFuture<Result> south = CompletableFuture.supplyAsync(
        () -> scanner("race-south", ticket + "\n", "--event", GATE_EVENT, "--gate", GATE));
    String both = north.join().out() + south.join().out();

    assertEquals(1, countOf(both, "[GREEN ] OPEN"), both);
    assertEquals(1, countOf(both, "already used"), both);
  }

  // E2E-08: rejections: unknown ticket, wrong venue gate, wrong event.
  @Test
  @Order(8)
  void scannerRejectsInvalidTickets() {
    String ticket = buyGateTickets("a", 1).get(0);

    Result unknown = scanner("north", "tkt_does_not_exist\n", "--event", GATE_EVENT,
        "--gate", GATE);
    Result wrongGate = scanner("chicago", ticket + "\n", "--event", GATE_EVENT,
        "--gate", OTHER_VENUE_GATE);
    Result wrongEvent = scanner("north", ticket + "\n", "--event", "evt_001", "--gate", GATE);

    assertTrue(unknown.out().contains("is not a valid ticket"), unknown.out());
    assertTrue(wrongGate.out().contains("cannot enter at this gate's venue"), wrongGate.out());
    assertTrue(wrongEvent.out().contains("is for a different event"), wrongEvent.out());
    // None of the rejections used the ticket.
    Result admit = scanner("north", ticket + "\n", "--event", GATE_EVENT, "--gate", GATE);
    assertTrue(admit.out().contains("[GREEN ] OPEN"), admit.out());
  }

  // E2E-09: VERIFY mode checks without using the ticket.
  @Test
  @Order(9)
  void verifyModeDoesNotUseTicket() {
    String ticket = buyGateTickets("a", 1).get(0);

    Result verify = scanner("desk", ticket + "\n", "--event", GATE_EVENT, "--mode", "VERIFY");
    Result redeem = scanner("north", ticket + "\n", "--event", GATE_EVENT, "--gate", GATE);

    assertTrue(verify.out().contains("[GREEN ] VALID"), verify.out());
    assertTrue(redeem.out().contains("[GREEN ] OPEN"), redeem.out());
  }

  // E2E-10: the end-of-shift report matches the service's per-scanner record.
  @Test
  @Order(10)
  void scannerReportReconcilesWithService() {
    List<String> tickets = buyGateTickets("a", 2);
    String input = tickets.get(0) + "\n" + tickets.get(1) + "\ntkt_fake_" + run + "\n";
    scanner("audit", input, "--event", GATE_EVENT, "--gate", GATE);

    Result report = scanner("audit", "", "--event", GATE_EVENT, "report");

    assertEquals(0, report.code(), report.out());
    assertTrue(report.out().contains("RECONCILED"), report.out());
    assertTrue(report.out().matches("(?s).*ADMIT\\s+2\\s+2.*"), report.out());
    assertTrue(report.out().matches("(?s).*NOT_FOUND\\s+1\\s+1.*"), report.out());
  }

  // E2E-11: tickets exported by the storefront are scanned from a file.
  @Test
  @Order(11)
  void exportedTicketFileIsScanned() {
    Result buy = storefront("c", "buy", "--event", GATE_EVENT, "--qty", "2",
        "--customer", "cust-c-" + run, "--card", CARD);
    Path file = tempDir.resolve("tickets.txt");
    Result export = storefront("c", "export", "--order", orderId(buy.out()),
        "--file", file.toString());

    Result scan = scanner("file", "", "--event", GATE_EVENT, "--gate", GATE,
        "--input", file.toString());

    assertEquals(0, export.code(), export.out());
    assertEquals(2, countOf(scan.out(), "[GREEN ] OPEN"), scan.out());
  }

  // E2E-12: an unreachable service makes the gate fail closed and queue the scan.
  @Test
  @Order(12)
  void unreachableServiceFailsClosed() {
    List<String> all = List.of("--base-url", "http://127.0.0.1:9", "--scanner-id",
        "offline-" + run, "--data-dir", tempDir.resolve("offline").toString(),
        "--attempts", "1", "--event", GATE_EVENT);
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    int code = GateScannerApp.run(all.toArray(String[]::new),
        new ByteArrayInputStream("tkt_any\n".getBytes(StandardCharsets.UTF_8)),
        new PrintStream(bytes, true, StandardCharsets.UTF_8));

    assertEquals(1, code);
    assertTrue(bytes.toString(StandardCharsets.UTF_8).contains("[AMBER ] STAFF"));
  }

  private static int countOf(String text, String needle) {
    int count = 0;
    for (int i = text.indexOf(needle); i >= 0; i = text.indexOf(needle, i + 1)) {
      count++;
    }
    return count;
  }
}
