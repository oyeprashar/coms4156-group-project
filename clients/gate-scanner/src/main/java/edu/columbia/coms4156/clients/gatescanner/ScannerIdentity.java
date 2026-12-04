/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Gives each scanner a stable ID. The service records this ID with every scan, which is how it
 * tells scanner instances apart. If none is configured, an ID is generated on first run and saved
 * in the data directory, so the same device keeps the same ID across restarts.
 */
public final class ScannerIdentity {

  private ScannerIdentity() {}

  /**
   * Returns the configured scanner ID, or the saved one, creating it if needed.
   *
   * @param configured value of {@code --scanner-id}, or {@code null}
   * @param dataDir scanner data directory
   * @return an ID such as {@code scanner-1a2b3c4d}
   */
  public static String resolve(String configured, Path dataDir) {
    if (configured != null && !configured.isBlank()) {
      return configured.trim();
    }
    Path file = dataDir.resolve("scanner-id");
    try {
      if (Files.exists(file)) {
        String saved = Files.readString(file, StandardCharsets.UTF_8).trim();
        if (!saved.isEmpty()) {
          return saved;
        }
      }
      String created = "scanner-" + UUID.randomUUID().toString().substring(0, 8);
      Files.createDirectories(dataDir);
      Files.writeString(file, created, StandardCharsets.UTF_8);
      return created;
    } catch (IOException exception) {
      throw new UncheckedIOException("Cannot store scanner ID in " + dataDir, exception);
    }
  }
}
