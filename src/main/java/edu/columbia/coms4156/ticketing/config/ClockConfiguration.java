/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Provides the clock used for time-based rules, so tests can replace it with a fixed clock. */
@Configuration
public class ClockConfiguration {

  /**
   * Returns the system clock in UTC.
   *
   * @return the clock used by services that make time-based decisions
   */
  @Bean
  public Clock clock() {
    return Clock.systemUTC();
  }
}
