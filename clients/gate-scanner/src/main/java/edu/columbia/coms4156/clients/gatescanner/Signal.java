/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

/** What the entrance hardware shows for a scan. */
public enum Signal {
  /** Green light and the turnstile unlocks. */
  GREEN_OPEN,
  /** Green light without unlocking (VERIFY mode). */
  GREEN_INFO,
  /** Red light; the turnstile stays locked. */
  RED_REJECT,
  /** Amber light; staff must check the ticket by hand (service unreachable). */
  AMBER_SEE_STAFF
}
