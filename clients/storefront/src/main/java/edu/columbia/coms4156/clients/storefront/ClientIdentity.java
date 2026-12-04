/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Gives each storefront installation a stable instance ID. The ID is generated on first run and
 * saved in the data directory, so two storefronts on different machines (or two data directories
 * on one machine) always send different {@code X-Client-Id} values.
 */
public final class ClientIdentity {

  private ClientIdentity() {}

  /**
   * Returns the configured instance ID, or the saved one, creating it if needed.
   *
   * @param configured value of {@code --instance}, or {@code null}
   * @param dataDir instance data directory
   * @return an ID such as {@code storefront-1a2b3c4d}
   */
  public static String resolve(String configured, Path dataDir) {
    if (configured != null && !configured.isBlank()) {
      return configured.trim();
    }
    Path file = dataDir.resolve("instance-id");
    try {
      if (Files.exists(file)) {
        String saved = Files.readString(file, StandardCharsets.UTF_8).trim();
        if (!saved.isEmpty()) {
          return saved;
        }
      }
      String created = "storefront-" + UUID.randomUUID().toString().substring(0, 8);
      Files.createDirectories(dataDir);
      Files.writeString(file, created, StandardCharsets.UTF_8);
      return created;
    } catch (IOException exception) {
      throw new UncheckedIOException("Cannot store instance ID in " + dataDir, exception);
    }
  }
}
