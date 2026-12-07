/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.config;

import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Re-runs {@code db/seed.sql} on a schedule while the service is running.
 *
 * <p>The seed sets event start times relative to the time it runs, and restocks the demo event
 * when it runs low. Spring loads it only at startup, but a Cloud Run instance can run for days, so
 * without this job the demo event ({@code evt_gate_demo}, "two hours from now") would start, then
 * leave its entry window, and could no longer be bought or scanned. The seed is idempotent: it
 * adds missing rows and moves start times forward, and never removes reservations or tickets.
 *
 * <p>The job is active only when the seed is loaded at startup ({@code SEED_DATABASE=always},
 * as in the cloud deployment and CI). The interval is {@code ticketing.seed.refresh-interval}
 * (environment variable {@code SEED_REFRESH_INTERVAL}, default one hour).
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "spring.sql.init.mode", havingValue = "always")
public class SeedDataRefresher {

  /** Classpath location of the seed script. */
  public static final String SEED_SCRIPT = "db/seed.sql";

  private static final Logger LOG = LoggerFactory.getLogger(SeedDataRefresher.class);

  private final DataSource dataSource;

  /**
   * Creates the job.
   *
   * @param dataSource database to seed
   */
  public SeedDataRefresher(DataSource dataSource) {
    this.dataSource = dataSource;
  }

  /** Runs the seed script; each run starts a fixed delay after the previous one finished. */
  @Scheduled(
      initialDelayString = "${ticketing.seed.refresh-interval:PT1H}",
      fixedDelayString = "${ticketing.seed.refresh-interval:PT1H}")
  public void refresh() {
    ResourceDatabasePopulator populator =
        new ResourceDatabasePopulator(new ClassPathResource(SEED_SCRIPT));
    populator.setSqlScriptEncoding("UTF-8");
    populator.execute(dataSource);
    LOG.info("Refreshed seed data from {}", SEED_SCRIPT);
  }
}
