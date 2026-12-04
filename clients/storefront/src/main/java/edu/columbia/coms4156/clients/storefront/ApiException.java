/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

/** An error response from the ticketing service, or a failure to reach it. */
public class ApiException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final int status;
  private final String errorCode;

  /**
   * Creates the exception.
   *
   * @param status HTTP status, or 0 if the service could not be reached
   * @param errorCode the {@code error} field of the response body, if any
   * @param message human-readable description
   */
  public ApiException(int status, String errorCode, String message) {
    super(message);
    this.status = status;
    this.errorCode = errorCode;
  }

  public int getStatus() {
    return status;
  }

  public String getErrorCode() {
    return errorCode;
  }
}
