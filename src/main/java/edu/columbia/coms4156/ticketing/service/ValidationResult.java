/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

/**
 * Result codes returned by ticket validation (Operation 4). The checks run in the order listed
 * here, and the first failing check decides the result.
 */
public enum ValidationResult {
  /** No ticket has the scanned ID. */
  NOT_FOUND,
  /** The ticket is for a different event than the one being admitted. */
  WRONG_EVENT,
  /** A reservation ID was sent and the ticket belongs to a different reservation. */
  WRONG_RESERVATION,
  /** The ticket was cancelled, or its reservation is no longer confirmed. */
  CANCELLED,
  /** The ticket was already redeemed; the response includes the first redemption. */
  ALREADY_USED,
  /** A gate ID was sent and that gate is not at the event's venue. */
  WRONG_GATE,
  /** Entry for the event has not opened yet. */
  NOT_YET_VALID,
  /** Entry for the event has closed. */
  EXPIRED,
  /** VERIFY mode: the ticket is valid and was not used. */
  VALID,
  /** REDEEM mode: the ticket is valid and is now marked used. */
  ADMIT;

  /**
   * Returns whether this result lets the ticket holder in.
   *
   * @return {@code true} for {@link #VALID} and {@link #ADMIT}
   */
  public boolean isAccepted() {
    return this == VALID || this == ADMIT;
  }
}
