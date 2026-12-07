/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.e2e;

import static org.junit.jupiter.api.Assumptions.assumeFalse;

import edu.columbia.coms4156.clients.storefront.StorefrontApp;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

/**
 * The service the E2E tests run against, and a readiness check shared by all E2E classes.
 *
 * <p>The URL comes from the {@code e2e.baseUrl} system property, set by Gradle from
 * {@code -Pe2e.baseUrl}, {@code TICKETING_BASE_URL}, or (for {@code :e2e:cloudTest}) the Cloud Run
 * URL. When it is blank the tests are skipped.
 */
final class E2eTarget {

  /** Seeded event that starts about two hours after each seed run (see db/seed.sql). */
  static final String GATE_EVENT = "evt_gate_demo";

  private static final Duration READY_TIMEOUT = Duration.ofSeconds(90);

  private static volatile boolean ready;
  private static volatile String notReadyMessage;

  private E2eTarget() {}

  /**
   * Returns the service URL, skipping the calling test when none is configured.
   *
   * @return base URL of the service under test
   */
  static String baseUrl() {
    String baseUrl = System.getProperty("e2e.baseUrl", "");
    assumeFalse(
        baseUrl.isBlank(),
        "Set -Pe2e.baseUrl or TICKETING_BASE_URL, or run :e2e:cloudTest, to run E2E tests");
    return baseUrl;
  }

  /**
   * Waits until the service lists the gate demo event, then returns the service URL.
   *
   * <p>On Cloud Run the seed is refreshed hourly by a background job, and an idle instance gets
   * CPU only while it serves requests, so an overdue refresh can run just after the first
   * request arrives. Polling for up to 90 seconds gives it time, and a clear failure message
   * replaces a dozen confusing ones when the deployment's demo data is out of date.
   *
   * @return base URL of the service under test
   */
  static String readyBaseUrl() {
    String baseUrl = baseUrl();
    if (ready) {
      return baseUrl;
    }
    if (notReadyMessage != null) {
      // Already waited once in this run; fail the remaining tests at once.
      throw new AssertionError(notReadyMessage);
    }
    Path dataDir;
    try {
      dataDir = Files.createTempDirectory("e2e-ready");
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
    Instant deadline = Instant.now().plus(READY_TIMEOUT);
    String lastOutput = "";
    while (Instant.now().isBefore(deadline)) {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      StorefrontApp.run(
          new String[] {
            "--base-url", baseUrl, "--instance", "e2e-readiness", "--data-dir",
            dataDir.toString(), "search", "--keyword", "Doors Open"
          },
          new PrintStream(bytes, true, StandardCharsets.UTF_8));
      lastOutput = bytes.toString(StandardCharsets.UTF_8);
      if (lastOutput.contains(GATE_EVENT + " ")) {
        ready = true;
        return baseUrl;
      }
      try {
        Thread.sleep(3000);
      } catch (InterruptedException exception) {
        Thread.currentThread().interrupt();
        break;
      }
    }
    notReadyMessage =
        "The service at " + baseUrl + " does not list " + GATE_EVENT + " as an upcoming event."
            + " Its seed data is out of date: deploy a version with SeedDataRefresher and"
            + " SEED_DATABASE=always (docs/DEPLOYMENT.md). Last search output:\n" + lastOutput;
    throw new AssertionError(notReadyMessage);
  }
}
