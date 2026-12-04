/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

import java.io.PrintStream;

/** A simulated turnstile that prints each signal, used for demos and on laptops. */
public class ConsoleTurnstile implements Turnstile {

  private final PrintStream out;

  /**
   * Creates the turnstile.
   *
   * @param out where to print signals
   */
  public ConsoleTurnstile(PrintStream out) {
    this.out = out;
  }

  @Override
  public void signal(Signal signal, String message) {
    String light =
        switch (signal) {
          case GREEN_OPEN -> "[GREEN ] OPEN  ";
          case GREEN_INFO -> "[GREEN ] VALID ";
          case RED_REJECT -> "[RED   ] DENY  ";
          case AMBER_SEE_STAFF -> "[AMBER ] STAFF ";
        };
    out.println(light + message);
  }
}
