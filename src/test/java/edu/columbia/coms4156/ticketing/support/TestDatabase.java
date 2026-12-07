/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.support;

import jakarta.persistence.EntityManager;

/**
 * Shared teardown for tests that use the in-memory database. Every Spring test class calls
 * {@link #clear} in its setup, so test classes that share a cached application context (and so
 * the same H2 database) start from empty tables.
 */
public final class TestDatabase {

  private TestDatabase() {}

  /**
   * Deletes every row from every table, children before parents. Must run in a transaction.
   *
   * @param entityManager entity manager of the test's application context
   */
  public static void clear(EntityManager entityManager) {
    entityManager.flush();
    entityManager.createQuery("delete from TicketScanEntity").executeUpdate();
    entityManager.createQuery("delete from TicketEntity").executeUpdate();
    entityManager.createQuery("delete from ReservationEntity").executeUpdate();
    entityManager.createQuery("delete from InventoryEntity").executeUpdate();
    entityManager.createQuery("delete from GateEntity").executeUpdate();
    entityManager.createQuery("delete from EventEntity").executeUpdate();
    entityManager.createQuery("delete from VenueEntity").executeUpdate();
    entityManager.clear();
  }
}
