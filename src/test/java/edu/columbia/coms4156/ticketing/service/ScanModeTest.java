/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Unit tests for {@link ScanMode#parse}. Partitions are listed in docs/TESTING.md (U-MODE). */
class ScanModeTest {

  // Valid partitions: exact, lower/mixed case, surrounded by spaces.
  @ParameterizedTest
  @CsvSource({
    "VERIFY, VERIFY",
    "REDEEM, REDEEM",
    "verify, VERIFY",
    "Redeem, REDEEM",
    "'  REDEEM  ', REDEEM"
  })
  void parsesValidModes(String input, ScanMode expected) {
    assertEquals(expected, ScanMode.parse(input));
  }

  // Invalid partitions: missing (null, empty, blank).
  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   "})
  void rejectsMissingMode(String input) {
    IllegalArgumentException exception =
        assertThrows(IllegalArgumentException.class, () -> ScanMode.parse(input));
    assertEquals("mode is required and must be VERIFY or REDEEM", exception.getMessage());
  }

  // Invalid partition: present but not a known mode (including near misses).
  @ParameterizedTest
  @ValueSource(strings = {"SCAN", "REDEEMED", "VERIFY REDEEM", "1"})
  void rejectsUnknownMode(String input) {
    assertThrows(IllegalArgumentException.class, () -> ScanMode.parse(input));
  }
}
