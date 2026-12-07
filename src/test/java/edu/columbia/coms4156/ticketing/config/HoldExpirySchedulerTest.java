/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.config;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.columbia.coms4156.ticketing.service.HoldExpiryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Unit tests for {@link HoldExpiryScheduler}: each run delegates to the expiry service. */
@ExtendWith(MockitoExtension.class)
class HoldExpirySchedulerTest {

  @Mock private HoldExpiryService holdExpiryService;

  @Test
  void eachRunExpiresHolds() {
    when(holdExpiryService.expireHolds()).thenReturn(0, 3);
    HoldExpiryScheduler scheduler = new HoldExpiryScheduler(holdExpiryService);

    scheduler.releaseExpiredHolds();
    scheduler.releaseExpiredHolds();

    verify(holdExpiryService, times(2)).expireHolds();
  }
}
