/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Decides whether a ticket can be used at the current time, based on the event's start time.
 *
 * <p>Entry opens {@code entryOpensBefore} before the event starts and closes
 * {@code entryClosesAfter} after it starts. Both ends of the window are inclusive. The window is
 * configured with {@code ticketing.validation.entry-opens-before} and
 * {@code ticketing.validation.entry-closes-after} (ISO-8601 durations such as {@code PT24H}).
 */
@Component
public final class AdmissionPolicy {

  private final Duration entryOpensBefore;
  private final Duration entryClosesAfter;

  /**
   * Creates the policy.
   *
   * @param entryOpensBefore how long before the event start tickets become valid
   * @param entryClosesAfter how long after the event start tickets stay valid
   * @throws IllegalArgumentException if either duration is negative
   */
  public AdmissionPolicy(
      @Value("${ticketing.validation.entry-opens-before:PT24H}") Duration entryOpensBefore,
      @Value("${ticketing.validation.entry-closes-after:PT12H}") Duration entryClosesAfter) {
    if (entryOpensBefore.isNegative() || entryClosesAfter.isNegative()) {
      throw new IllegalArgumentException("Admission window durations cannot be negative");
    }
    this.entryOpensBefore = entryOpensBefore;
    this.entryClosesAfter = entryClosesAfter;
  }

  /**
   * Checks the admission window for an event.
   *
   * @param eventStart the event's start time
   * @param now the server's current time
   * @return {@link ValidationResult#NOT_YET_VALID} before the window, {@link
   *     ValidationResult#EXPIRED} after it, or empty while entry is open
   */
  public Optional<ValidationResult> check(OffsetDateTime eventStart, OffsetDateTime now) {
    if (now.isBefore(eventStart.minus(entryOpensBefore))) {
      return Optional.of(ValidationResult.NOT_YET_VALID);
    }
    if (now.isAfter(eventStart.plus(entryClosesAfter))) {
      return Optional.of(ValidationResult.EXPIRED);
    }
    return Optional.empty();
  }

  public Duration getEntryOpensBefore() {
    return entryOpensBefore;
  }

  public Duration getEntryClosesAfter() {
    return entryClosesAfter;
  }
}
