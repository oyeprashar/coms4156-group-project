/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Unit tests for {@link AdmissionPolicy}. The window is 24 hours before to 12 hours after the
 * event start; times are tested one nanosecond below, at, and above each boundary (U-WINDOW).
 */
class AdmissionPolicyTest {

  private static final OffsetDateTime START = OffsetDateTime.of(2026, 12, 5, 20, 0, 0, 0,
      ZoneOffset.UTC);

  private AdmissionPolicy policy;

  @BeforeEach
  void setUp() {
    policy = new AdmissionPolicy(Duration.ofHours(24), Duration.ofHours(12));
  }

  @ParameterizedTest(name = "{0} ns from start -> {1}")
  @CsvSource({
    // Below, at, and above the opening boundary (start - 24h).
    "-86400000000001, NOT_YET_VALID",
    "-86400000000000, OPEN",
    "-86399999999999, OPEN",
    // The start itself.
    "0, OPEN",
    // Below, at, and above the closing boundary (start + 12h).
    "43199999999999, OPEN",
    "43200000000000, OPEN",
    "43200000000001, EXPIRED",
    // Far outside the window.
    "-604800000000000, NOT_YET_VALID",
    "604800000000000, EXPIRED"
  })
  void checksTimeAgainstWindow(long nanosFromStart, String expected) {
    Optional<ValidationResult> result = policy.check(START, START.plusNanos(nanosFromStart));

    if ("OPEN".equals(expected)) {
      assertTrue(result.isEmpty());
    } else {
      assertEquals(ValidationResult.valueOf(expected), result.orElseThrow());
    }
  }

  @Test
  void zeroLengthWindowOnlyAdmitsAtStart() {
    AdmissionPolicy exact = new AdmissionPolicy(Duration.ZERO, Duration.ZERO);

    assertTrue(exact.check(START, START).isEmpty());
    assertEquals(
        ValidationResult.NOT_YET_VALID, exact.check(START, START.minusNanos(1)).orElseThrow());
    assertEquals(ValidationResult.EXPIRED, exact.check(START, START.plusNanos(1)).orElseThrow());
  }

  @Test
  void rejectsNegativeDurations() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new AdmissionPolicy(Duration.ofSeconds(-1), Duration.ZERO));
    assertThrows(
        IllegalArgumentException.class,
        () -> new AdmissionPolicy(Duration.ZERO, Duration.ofSeconds(-1)));
  }

  @Test
  void exposesConfiguredDurations() {
    assertEquals(Duration.ofHours(24), policy.getEntryOpensBefore());
    assertEquals(Duration.ofHours(12), policy.getEntryClosesAfter());
  }
}
