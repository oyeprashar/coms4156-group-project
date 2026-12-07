/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Unit tests for {@link ValidationResult#isAccepted}. */
class ValidationResultTest {

  @ParameterizedTest
  @EnumSource(names = {"VALID", "ADMIT"})
  void acceptingResults(ValidationResult result) {
    assertTrue(result.isAccepted());
  }

  @ParameterizedTest
  @EnumSource(names = {"VALID", "ADMIT"}, mode = EnumSource.Mode.EXCLUDE)
  void rejectingResults(ValidationResult result) {
    assertFalse(result.isAccepted());
  }
}
