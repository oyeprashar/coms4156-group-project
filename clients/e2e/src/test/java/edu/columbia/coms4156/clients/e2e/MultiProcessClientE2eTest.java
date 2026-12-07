/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.e2e;

import static edu.columbia.coms4156.clients.e2e.E2eTarget.GATE_EVENT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.columbia.coms4156.clients.gatescanner.GateScannerApp;
import edu.columbia.coms4156.clients.storefront.StorefrontApp;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * End-to-end tests E2E-13 to E2E-15 (docs/E2E_CHECKLIST.md). They are written for the deployed
 * service but run against any URL.
 *
 * <p>Unlike {@link ClientServiceE2eTest}, which calls the client programs in this JVM, E2E-13
 * starts every storefront and gate scanner as its own operating-system process with its own
 * instance ID and data directory, the way separate box offices and entrance devices would run
 * them, and runs them at the same time against one service.
 */
class MultiProcessClientE2eTest {

  private static final String CARD = "4242424242424242";
  private static final Pattern TICKET = Pattern.compile("TICKET (\\S+)");
  private static final Pattern START = Pattern.compile(
      "^" + GATE_EVENT + " .*?(\\d{4}-\\d{2}-\\d{2}T\\S+)", Pattern.MULTILINE);
  private static final Duration PROCESS_TIMEOUT = Duration.ofMinutes(2);

  @TempDir Path tempDir;

  private String baseUrl;
  private String run;

  @BeforeEach
  void setUp() {
    baseUrl = E2eTarget.baseUrl();
    run = UUID.randomUUID().toString().substring(0, 8);
  }

  /** A client program started in its own JVM. */
  private record ClientProcess(String name, Process process, Path log) {

    String awaitOutput(int expectedExitCode) {
      try {
        assertTrue(process.waitFor(PROCESS_TIMEOUT.toSeconds(), TimeUnit.SECONDS),
            name + " did not finish in " + PROCESS_TIMEOUT);
        String out = Files.readString(log, StandardCharsets.UTF_8);
        assertEquals(expectedExitCode, process.exitValue(), name + " output:\n" + out);
        return out;
      } catch (IOException exception) {
        throw new UncheckedIOException(exception);
      } catch (InterruptedException exception) {
        Thread.currentThread().interrupt();
        throw new AssertionError(exception);
      }
    }
  }

  private ClientProcess start(String name, Class<?> mainClass, List<String> args) {
    String classpath = System.getProperty("e2e.clientClasspath",
        System.getProperty("java.class.path"));
    List<String> command = new ArrayList<>(List.of(
        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
        "-cp", classpath, mainClass.getName()));
    command.addAll(args);
    Path log = tempDir.resolve(name + ".log");
    try {
      Process process = new ProcessBuilder(command)
          .redirectErrorStream(true)
          .redirectOutput(log.toFile())
          .redirectInput(ProcessBuilder.Redirect.from(emptyFile()))
          .start();
      return new ClientProcess(name, process, log);
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  private File emptyFile() {
    Path empty = tempDir.resolve("empty-input");
    try {
      if (Files.notExists(empty)) {
        Files.createFile(empty);
      }
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
    return empty.toFile();
  }

  private ClientProcess storefront(String name, String... args) {
    List<String> all = new ArrayList<>(List.of("--base-url", baseUrl,
        "--instance", "storefront-" + name + "-" + run,
        "--data-dir", tempDir.resolve(name).toString()));
    all.addAll(List.of(args));
    return start(name, StorefrontApp.class, all);
  }

  private ClientProcess scanner(String name, String... args) {
    List<String> all = new ArrayList<>(List.of("--base-url", baseUrl,
        "--scanner-id", "scanner-" + name + "-" + run,
        "--data-dir", tempDir.resolve(name).toString(), "--event", GATE_EVENT));
    all.addAll(List.of(args));
    return start(name, GateScannerApp.class, all);
  }

  private static List<String> tickets(String out) {
    List<String> tickets = new ArrayList<>();
    Matcher matcher = TICKET.matcher(out);
    while (matcher.find()) {
      tickets.add(matcher.group(1));
    }
    return tickets;
  }

  private static int countOf(String text, String needle) {
    int count = 0;
    for (int i = text.indexOf(needle); i >= 0; i = text.indexOf(needle, i + 1)) {
      count++;
    }
    return count;
  }

  // E2E-13: two storefront processes buy at the same time, then three gate scanner processes
  // at two gates scan all of the tickets at the same time, each in a different order. Every
  // ticket opens exactly one turnstile, and each scanner's journal reconciles with the
  // service's per-scanner record.
  @Test
  void separateClientProcessesShareOneService() throws IOException {
    E2eTarget.readyBaseUrl();
    ClientProcess boxOffice = storefront("box-office", "buy", "--event", GATE_EVENT,
        "--qty", "2", "--customer", "cust-box-" + run, "--card", CARD);
    ClientProcess kiosk = storefront("kiosk", "buy", "--event", GATE_EVENT,
        "--qty", "2", "--customer", "cust-kiosk-" + run, "--card", CARD);
    List<String> tickets = new ArrayList<>(tickets(boxOffice.awaitOutput(0)));
    tickets.addAll(tickets(kiosk.awaitOutput(0)));
    assertEquals(4, tickets.size(), "each storefront bought two tickets");

    List<String> gates = List.of("gate-msg-north", "gate-msg-south", "gate-msg-north");
    List<ClientProcess> scanners = new ArrayList<>();
    for (int i = 0; i < gates.size(); i++) {
      List<String> order = new ArrayList<>(tickets);
      Collections.rotate(order, i);
      Path input = tempDir.resolve("tickets-" + i + ".txt");
      Files.write(input, order, StandardCharsets.UTF_8);
      scanners.add(scanner("gate-" + i, "--gate", gates.get(i), "--input", input.toString()));
    }
    StringBuilder allScans = new StringBuilder();
    for (ClientProcess scanner : scanners) {
      allScans.append(scanner.awaitOutput(0));
    }

    assertEquals(4, countOf(allScans.toString(), "[GREEN ] OPEN"), allScans.toString());
    assertEquals(8, countOf(allScans.toString(), "already used"), allScans.toString());
    for (int i = 0; i < gates.size(); i++) {
      String report = scanner("gate-" + i, "report").awaitOutput(0);
      assertTrue(report.contains("RECONCILED"), report);
    }
  }

  // E2E-14: the service (behind Cloud Run's front end) receives each instance's X-Client-Id
  // header and echoes it; an invalid value is replaced, not trusted.
  @Test
  void serviceEchoesEachClientInstanceId() throws IOException, InterruptedException {
    HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    String instanceId = "e2e-probe-" + run;

    HttpResponse<String> valid = http.send(
        request(instanceId), HttpResponse.BodyHandlers.ofString());
    HttpResponse<String> invalid = http.send(
        request("not a valid id"), HttpResponse.BodyHandlers.ofString());

    assertEquals(200, valid.statusCode(), valid.body());
    assertEquals(instanceId, valid.headers().firstValue("X-Client-Id").orElse(""));
    assertTrue(valid.headers().firstValue("Content-Type").orElse("").contains("json"));
    assertEquals("invalid", invalid.headers().firstValue("X-Client-Id").orElse(""));
  }

  private HttpRequest request(String clientId) {
    return HttpRequest.newBuilder(URI.create(baseUrl + "/v1/events?pageSize=1"))
        .timeout(Duration.ofSeconds(30))
        .header("X-Client-Id", clientId)
        .GET()
        .build();
  }

  // E2E-15: the deployment's demo data is current: the gate demo event is on sale (it has not
  // started) and its tickets can already be scanned (entry opens 24 hours before the start).
  @Test
  void demoEventIsOnSaleAndInsideEntryWindow() {
    E2eTarget.readyBaseUrl();
    String out = storefront("search", "search", "--keyword", "Doors Open").awaitOutput(0);

    Matcher matcher = START.matcher(out);
    assertTrue(matcher.find(), out);
    Duration untilStart = Duration.between(
        OffsetDateTime.now(), OffsetDateTime.parse(matcher.group(1)));
    assertTrue(untilStart.compareTo(Duration.ZERO) > 0, "demo event has already started: " + out);
    assertTrue(untilStart.compareTo(Duration.ofHours(24)) < 0,
        "demo event is outside the 24-hour entry window: " + out);
  }
}
