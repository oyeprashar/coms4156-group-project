package edu.columbia.coms4156.ticketing.controller;

import edu.columbia.coms4156.ticketing.service.EventAlreadyStartedException;
import edu.columbia.coms4156.ticketing.service.InsufficientAvailabilityException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Handles errors raised by the reservation API.
 *
 * <p>Invalid request fields (IllegalArgumentException) are handled by {@link
 * ReservationController} itself. This class used to have a second IllegalArgumentException
 * handler that could never run, because a controller's own handler takes precedence; it was
 * removed after AI static analysis (Claude Code, Claude Opus 5.5) reported it as dead code.
 */
@RestControllerAdvice(assignableTypes = ReservationController.class)
public class ReservationExceptionHandler {

  /** Returns a conflict response when too few tickets are available. */
  @ExceptionHandler(InsufficientAvailabilityException.class)
  public ResponseEntity<Map<String, Object>> handleInsufficientAvailability(
      InsufficientAvailabilityException exception) {

    Map<String, Object> body =
        Map.of(
            "error", "INSUFFICIENT_AVAILABILITY",
            "requestedQuantity", exception.getRequestedQuantity(),
            "availableQuantity", exception.getAvailableQuantity());

    return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
  }

  /**
   * Returns a conflict response when the event has already started. AI Generated (Claude Code,
   * Claude Opus 5.5).
   */
  @ExceptionHandler(EventAlreadyStartedException.class)
  public ResponseEntity<Map<String, Object>> handleEventAlreadyStarted(
      EventAlreadyStartedException exception) {

    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(Map.of("error", "EVENT_ALREADY_STARTED", "eventId", exception.getEventId()));
  }
}
