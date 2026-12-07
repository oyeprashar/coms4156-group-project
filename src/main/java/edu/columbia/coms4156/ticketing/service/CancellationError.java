package edu.columbia.coms4156.ticketing.service;

/** Reasons a reservation cancellation can be rejected, each with a client-readable message. */
public enum CancellationError {
  RESERVATION_NOT_FOUND("No reservation exists with this ID."),
  RESERVATION_NOT_OWNED("This reservation belongs to a different customer."),
  RESERVATION_ALREADY_CONFIRMED(
      "The reservation is already confirmed and its tickets are issued, so it cannot be"
          + " cancelled."),
  // Added after static analysis found that cancelling an expired or cancelled reservation
  // returned HTTP 500. AI Generated (Claude Code, Claude Opus 5.5).
  RESERVATION_EXPIRED(
      "The hold on this reservation has expired and its tickets were already released."),
  RESERVATION_ALREADY_CANCELLED("The reservation was already cancelled.");

  private final String message;

  CancellationError(String message) {
    this.message = message;
  }

  /** Returns the explanation sent to the client in the error response. */
  public String getMessage() {
    return message;
  }
}
