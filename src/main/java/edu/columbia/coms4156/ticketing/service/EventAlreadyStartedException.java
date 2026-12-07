/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

/** Thrown when a reservation is requested for an event that has already started. */
public class EventAlreadyStartedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final String eventId;

  /**
   * Creates the exception.
   *
   * @param eventId event that is no longer on sale
   */
  public EventAlreadyStartedException(String eventId) {
    super("EVENT_ALREADY_STARTED");
    this.eventId = eventId;
  }

  public String getEventId() {
    return eventId;
  }
}
