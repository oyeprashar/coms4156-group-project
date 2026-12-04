/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.config;

import edu.columbia.coms4156.ticketing.service.HoldExpiryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs {@link HoldExpiryService} in the background. The interval is set with
 * {@code ticketing.holds.sweep-interval} (default {@code PT30S}). Set
 * {@code ticketing.holds.sweeper-enabled=false} to turn it off, as the tests do so they control
 * when holds expire.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(
    name = "ticketing.holds.sweeper-enabled",
    havingValue = "true",
    matchIfMissing = true)
public class HoldExpiryScheduler {

  private static final Logger LOG = LoggerFactory.getLogger(HoldExpiryScheduler.class);

  private final HoldExpiryService holdExpiryService;

  /**
   * Creates the scheduler.
   *
   * @param holdExpiryService service that expires holds
   */
  public HoldExpiryScheduler(HoldExpiryService holdExpiryService) {
    this.holdExpiryService = holdExpiryService;
  }

  /** Expires overdue holds; runs on a fixed delay after the previous run finishes. */
  @Scheduled(
      initialDelayString = "${ticketing.holds.sweep-interval:PT30S}",
      fixedDelayString = "${ticketing.holds.sweep-interval:PT30S}")
  public void releaseExpiredHolds() {
    int expired = holdExpiryService.expireHolds();
    if (expired > 0) {
      LOG.info("Released {} expired reservation hold(s)", expired);
    }
  }
}
