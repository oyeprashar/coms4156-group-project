package edu.columbia.coms4156.ticketing.service;

/** Exception for when reservation cannot be cancelled. */
public class ReservationCancellationException extends RuntimeException {

  // Added for PMD MissingSerialVersionUID. AI Generated (Claude Code, Claude Opus 5.5).
  private static final long serialVersionUID = 1L;
  private final CancellationError error;
  private final String reservationId;

  /** Creates an exception for a rejected cancellation of the reservation. */
  public ReservationCancellationException(CancellationError error, String reservationId) {
    super(error.name() + ": " + error.getMessage());
    this.error = error;
    this.reservationId = reservationId;
  }

  public CancellationError getError() {
    return error;
  }

  public String getReservationId() {
    return reservationId;
  }
}
