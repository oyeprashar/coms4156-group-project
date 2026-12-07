/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * Command-line entry point for the gate scanner client.
 *
 * <pre>
 * gate-scanner --event ID [--gate ID] [--scanner-id ID] [--mode REDEEM|VERIFY]
 *              [--input FILE] [--base-url URL] [--data-dir DIR] [COMMAND]
 *   scan    (default) read ticket IDs, one per line, from --input or standard input
 *           (a keyboard-wedge barcode reader types each ticket ID followed by Enter);
 *           type "quit" or end the input to stop
 *   flush   send scans that were queued while the service was unreachable
 *   report  compare this scanner's local journal with the service's record of its scans
 * </pre>
 */
public final class GateScannerApp {

  /** The deployed ticketing service on Google Cloud Run, used when no URL is given. */
  public static final String DEFAULT_BASE_URL = "https://ticketing-30511452582.us-east1.run.app";

  private GateScannerApp() {}

  /**
   * Picks the service URL: the {@code --base-url} option, else the {@code TICKETING_BASE_URL}
   * environment variable, else {@link #DEFAULT_BASE_URL} (the cloud deployment). Pass
   * {@code --base-url http://localhost:8080} to use a service running on this machine.
   *
   * @param option value of {@code --base-url}, or {@code null}
   * @param environment value of {@code TICKETING_BASE_URL}, or {@code null}
   * @return the URL to call
   */
  static String resolveBaseUrl(String option, String environment) {
    if (option != null && !option.isBlank()) {
      return option.trim();
    }
    if (environment != null && !environment.isBlank()) {
      return environment.trim();
    }
    return DEFAULT_BASE_URL;
  }

  /**
   * Runs the program and exits with its status code.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    System.exit(run(args, System.in, System.out));
  }

  /**
   * Runs one command.
   *
   * @param args command-line arguments
   * @param in barcode input when no {@code --input} file is given
   * @param out console and turnstile output
   * @return 0 on success, 1 if the report finds a mismatch or a scan needed staff, 2 on usage
   *     errors
   */
  public static int run(String[] args, InputStream in, PrintStream out) {
    Map<String, String> options = new HashMap<>();
    String command = "scan";
    for (int i = 0; i < args.length; i++) {
      if (args[i].startsWith("--")) {
        if (i + 1 >= args.length) {
          out.println("Missing value for " + args[i]);
          return 2;
        }
        options.put(args[i].substring(2), args[++i]);
      } else {
        command = args[i];
      }
    }
    String eventId = options.get("event");
    if (eventId == null || eventId.isBlank()) {
      out.println("--event is required");
      return 2;
    }
    String mode = options.getOrDefault("mode", "REDEEM").toUpperCase(java.util.Locale.ROOT);
    if (!"REDEEM".equals(mode) && !"VERIFY".equals(mode)) {
      out.println("--mode must be REDEEM or VERIFY");
      return 2;
    }
    String baseUrl = resolveBaseUrl(options.get("base-url"), System.getenv("TICKETING_BASE_URL"));
    Path dataDir =
        Path.of(
            options.getOrDefault(
                "data-dir", System.getProperty("user.home") + "/.ticketing-gate-scanner"));
    String scannerId = ScannerIdentity.resolve(options.get("scanner-id"), dataDir);
    Path scannerDir = dataDir.resolve(scannerId);

    ValidationApi api =
        new ValidationApi(
            baseUrl, scannerId, Integer.parseInt(options.getOrDefault("attempts", "3")), 250);
    ScanJournal journal = new ScanJournal(scannerDir, eventId);
    GateScanner scanner =
        new GateScanner(
            api,
            new ConsoleTurnstile(out),
            journal,
            new GateScanner.Config(
                eventId, scannerId, options.get("gate"), mode, Duration.ofSeconds(3)),
            Clock.systemUTC());

    out.println("Scanner " + scannerId + " at gate " + options.getOrDefault("gate", "(none)")
        + " for " + eventId + " in " + mode + " mode -> " + baseUrl);
    switch (command) {
      case "scan" -> {
        return scanLoop(scanner, options.get("input"), in, out);
      }
      case "flush" -> {
        out.println("Sent " + scanner.flushPending() + " queued scan(s)");
        return 0;
      }
      case "report" -> {
        return report(api, journal, scannerId, eventId, out);
      }
      default -> {
        out.println("Unknown command: " + command + " (use scan, flush, or report)");
        return 2;
      }
    }
  }

  private static int scanLoop(GateScanner scanner, String inputFile, InputStream in,
      PrintStream out) {
    boolean neededStaff = false;
    try (BufferedReader reader =
        inputFile == null
            ? new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))
            : Files.newBufferedReader(Path.of(inputFile), StandardCharsets.UTF_8)) {
      String line;
      while ((line = reader.readLine()) != null && !"quit".equalsIgnoreCase(line.trim())) {
        Signal signal = scanner.scan(line);
        neededStaff |= signal == Signal.AMBER_SEE_STAFF;
      }
    } catch (IOException exception) {
      out.println("Cannot read input: " + exception.getMessage());
      return 2;
    }
    out.println("Shift tally: " + scanner.getTally());
    return neededStaff ? 1 : 0;
  }

  private static int report(ValidationApi api, ScanJournal journal, String scannerId,
      String eventId, PrintStream out) {
    Map<String, Long> local = journal.counts();
    Map<String, Long> server = api.serverCounts(scannerId, eventId);
    boolean mismatch = false;
    TreeSet<String> codes = new TreeSet<>(local.keySet());
    codes.addAll(server.keySet());
    out.printf("%-18s %8s %8s%n", "RESULT", "LOCAL", "SERVICE");
    for (String code : codes) {
      long mine = local.getOrDefault(code, 0L);
      long theirs = server.getOrDefault(code, 0L);
      boolean differs = mine != theirs && !ScanJournal.PENDING.equals(code);
      mismatch |= differs;
      out.printf("%-18s %8d %8d%s%n", code, mine, theirs, differs ? "  <-- MISMATCH" : "");
    }
    if (local.containsKey(ScanJournal.PENDING)) {
      out.println(local.get(ScanJournal.PENDING) + " scan(s) still queued; run flush");
    }
    out.println(mismatch ? "RECONCILIATION FAILED" : "RECONCILED");
    return mismatch ? 1 : 0;
  }
}
