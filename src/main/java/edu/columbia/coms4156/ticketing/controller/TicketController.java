/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed and edited by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.controller;

import edu.columbia.coms4156.ticketing.pojo.ScannerActivityResponse;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationRequest;
import edu.columbia.coms4156.ticketing.pojo.TicketValidationResponse;
import edu.columbia.coms4156.ticketing.service.ScanConflictException;
import edu.columbia.coms4156.ticketing.service.TicketValidationService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * HTTP routes for ticket validation at venue entrances (Operation 4) and for reading back a
 * scanner instance's activity.
 */
@RestController
@RequestMapping("/v1")
public class TicketController {

  private final TicketValidationService validationService;

  /**
   * Creates the controller.
   *
   * @param validationService service that validates and redeems tickets
   */
  public TicketController(TicketValidationService validationService) {
    this.validationService = validationService;
  }

  /**
   * Validates a scanned ticket. Every processed scan returns HTTP 200 with a result code; HTTP
   * errors are used only for malformed requests (400) and conflicting scan IDs (409).
   *
   * @param request scan details
   * @return the validation result
   */
  @PostMapping("/validate-ticket")
  public TicketValidationResponse validateTicket(@RequestBody TicketValidationRequest request) {
    return validationService.validateTicket(request);
  }

  /**
   * Lists what one scanner instance has sent: result totals and its most recent scans.
   *
   * @param scannerId scanner instance ID
   * @param eventId optional event filter
   * @param limit maximum number of scans to list (1 to 500, default 50)
   * @return the scanner's activity
   */
  @GetMapping("/scanners/{scannerId}/scans")
  public ScannerActivityResponse getScannerActivity(
      @PathVariable String scannerId,
      @RequestParam(required = false) String eventId,
      @RequestParam(defaultValue = "" + TicketValidationService.DEFAULT_ACTIVITY_LIMIT)
          int limit) {
    return validationService.getScannerActivity(scannerId, eventId, limit);
  }

  /** Returns HTTP 400 for missing or invalid fields. */
  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Map<String, String>> handleInvalidRequest(
      IllegalArgumentException exception) {
    return badRequest(exception.getMessage());
  }

  /** Returns HTTP 400 when the body is missing or is not valid JSON. */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<Map<String, String>> handleUnreadableBody(
      HttpMessageNotReadableException exception) {
    return badRequest("Request body is missing or is not valid JSON");
  }

  /** Returns HTTP 400 when a query parameter has the wrong type, such as limit=abc. */
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<Map<String, String>> handleTypeMismatch(
      MethodArgumentTypeMismatchException exception) {
    return badRequest(exception.getName() + " has an invalid value");
  }

  /** Returns HTTP 409 when a scan ID is reused for a different scan. */
  @ExceptionHandler(ScanConflictException.class)
  public ResponseEntity<Map<String, String>> handleScanConflict(ScanConflictException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            Map.of(
                "error", "SCAN_ID_CONFLICT",
                "scanId", exception.getScanId(),
                "message", exception.getMessage()));
  }

  private static ResponseEntity<Map<String, String>> badRequest(String message) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(Map.of("error", "INVALID_REQUEST", "message", message));
  }
}
