/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

/** The entrance hardware a scanner drives. */
public interface Turnstile {

  /**
   * Shows a signal and, for {@link Signal#GREEN_OPEN}, unlocks the turnstile.
   *
   * @param signal what to show
   * @param message text for the attendant display
   */
  void signal(Signal signal, String message);
}
