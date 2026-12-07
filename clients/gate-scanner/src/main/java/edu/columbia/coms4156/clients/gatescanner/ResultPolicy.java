/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

/**
 * Turns a service result into what the entrance shows. Only ADMIT opens the turnstile; any result
 * code this scanner does not know (for example, one added to the API later) is treated as a
 * rejection, so the gate fails closed.
 */
public final class ResultPolicy {

  private ResultPolicy() {}

  /** Returns the signal for a result code. */
  public static Signal signalFor(String result) {
    if ("ADMIT".equals(result)) {
      return Signal.GREEN_OPEN;
    }
    if ("VALID".equals(result)) {
      return Signal.GREEN_INFO;
    }
    return Signal.RED_REJECT;
  }

  /** Returns the attendant's message for a result. */
  public static String messageFor(ScanResult scan) {
    String ticket = scan.ticketId();
    String text =
        switch (scan.result()) {
          case "ADMIT" -> "Welcome! " + ticket;
          case "VALID" -> ticket + " is valid (not used)";
          case "ALREADY_USED" -> ticket + " already used"
              + (scan.gate() == null ? "" : " at " + scan.gate())
              + (scan.redemptionTime() == null ? "" : " at " + scan.redemptionTime());
          case "WRONG_EVENT" -> ticket + " is for a different event";
          case "WRONG_RESERVATION" -> ticket + " is not part of this group booking";
          case "WRONG_GATE" -> ticket + " cannot enter at this gate's venue";
          case "CANCELLED" -> ticket + " was cancelled";
          case "NOT_FOUND" -> ticket + " is not a valid ticket";
          case "NOT_YET_VALID" -> ticket + ": doors are not open yet";
          case "EXPIRED" -> ticket + ": entry for this event has closed";
          default -> ticket + ": rejected (" + scan.result() + ")";
        };
    return scan.replayed() ? text + " (retry)" : text;
  }
}
