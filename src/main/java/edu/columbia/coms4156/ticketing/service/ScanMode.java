/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import java.util.Locale;

/** How a ticket validation request should treat a valid ticket. */
public enum ScanMode {
  /** Checks a ticket without using it, for example at a box office help desk. */
  VERIFY,
  /** Checks a ticket and marks it used, as an entrance turnstile does. */
  REDEEM;

  /**
   * Parses a mode sent by a client, ignoring case and surrounding spaces.
   *
   * @param value mode text from the request body
   * @return the matching mode
   * @throws IllegalArgumentException if the value is missing or is not VERIFY or REDEEM
   */
  public static ScanMode parse(String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("mode is required and must be VERIFY or REDEEM");
    }
    String normalized = value.trim().toUpperCase(Locale.ROOT);
    for (ScanMode mode : values()) {
      if (mode.name().equals(normalized)) {
        return mode;
      }
    }
    throw new IllegalArgumentException("mode must be VERIFY or REDEEM, but was: " + value.trim());
  }
}
