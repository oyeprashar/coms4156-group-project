package edu.columbia.coms4156.ticketing.service;

/** Reasons a reservation cancellation can be rejected. */
public enum CancellationError {
  RESERVATION_NOT_FOUND,
  RESERVATION_NOT_OWNED,
  RESERVATION_ALREADY_CONFIRMED,
  // Added after static analysis found that cancelling an expired or cancelled reservation
  // returned HTTP 500. AI Generated (Claude Code, Claude Opus 5.5).
  RESERVATION_EXPIRED,
  RESERVATION_ALREADY_CANCELLED
}
