/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.service;

/**
 * Thrown when a scan ID is reused for a different scan, or when two requests with the same new
 * scan ID arrive at the same moment. A scanner should generate a new scan ID for every physical
 * scan and reuse it only when retrying the same request.
 */
public class ScanConflictException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final String scanId;

  /**
   * Creates the exception.
   *
   * @param scanId the conflicting scan ID
   * @param message explanation returned to the client
   */
  public ScanConflictException(String scanId, String message) {
    super(message);
    this.scanId = scanId;
  }

  /**
   * Creates the exception with the database error that revealed the conflict.
   *
   * @param scanId the conflicting scan ID
   * @param message explanation returned to the client
   * @param cause the underlying error
   */
  public ScanConflictException(String scanId, String message, Throwable cause) {
    super(message, cause);
    this.scanId = scanId;
  }

  public String getScanId() {
    return scanId;
  }
}
