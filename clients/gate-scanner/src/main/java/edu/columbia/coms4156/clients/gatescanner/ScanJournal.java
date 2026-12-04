/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The scanner's local CSV log of every scan for one event:
 * {@code time,scanId,ticketId,mode,result}. Scans that could not reach the service are logged
 * with result {@code PENDING} and are sent again by {@code flush}. A later line for the same scan
 * ID replaces the earlier one.
 */
public class ScanJournal {

  /** Result recorded for scans that have not reached the service yet. */
  public static final String PENDING = "PENDING";

  private final Path file;

  /**
   * Opens the journal for an event.
   *
   * @param dataDir scanner data directory
   * @param eventId event the scanner admits
   */
  public ScanJournal(Path dataDir, String eventId) {
    this.file = dataDir.resolve("journal-" + eventId.replaceAll("[^A-Za-z0-9_-]", "_") + ".csv");
  }

  /** Appends one scan. */
  public void record(String scanId, String ticketId, String mode, String result) {
    String line =
        String.join(",", OffsetDateTime.now(ZoneOffset.UTC).toString(), scanId,
            ticketId.replace(",", " "), mode, result) + System.lineSeparator();
    try {
      Files.createDirectories(file.getParent());
      Files.writeString(file, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
          StandardOpenOption.APPEND);
    } catch (IOException exception) {
      throw new UncheckedIOException("Cannot write " + file, exception);
    }
  }

  /** Returns the latest entry for each scan ID, in first-seen order. */
  public List<Entry> latest() {
    if (!Files.exists(file)) {
      return List.of();
    }
    Map<String, Entry> byScan = new LinkedHashMap<>();
    try {
      for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
        String[] parts = line.split(",", -1);
        if (parts.length == 5) {
          byScan.put(parts[1], new Entry(parts[1], parts[2], parts[3], parts[4]));
        }
      }
    } catch (IOException exception) {
      throw new UncheckedIOException("Cannot read " + file, exception);
    }
    return new ArrayList<>(byScan.values());
  }

  /** Returns the number of scans per result, counting each scan ID once. */
  public Map<String, Long> counts() {
    Map<String, Long> counts = new TreeMap<>();
    for (Entry entry : latest()) {
      counts.merge(entry.result(), 1L, Long::sum);
    }
    return counts;
  }

  /**
   * One journal entry.
   *
   * @param scanId scan ID
   * @param ticketId ticket ID
   * @param mode REDEEM or VERIFY
   * @param result result code or PENDING
   */
  public record Entry(String scanId, String ticketId, String mode, String result) {}
}
