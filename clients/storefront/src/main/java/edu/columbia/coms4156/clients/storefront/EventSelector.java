/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Chooses which event to buy for a customer's request ("two concert tickets in New York for under
 * $300"). The service returns matching events; ranking them against a budget is storefront logic.
 */
public final class EventSelector {

  private EventSelector() {}

  /**
   * Picks the cheapest event that has enough tickets and fits the budget; ties go to the earlier
   * event.
   *
   * @param events candidate events from the search endpoint
   * @param quantity tickets wanted
   * @param budget most the customer will pay in total, including fees
   * @return the best event, or empty if none qualifies
   */
  public static Optional<EventSummary> cheapestWithinBudget(
      List<EventSummary> events, int quantity, BigDecimal budget) {
    return events.stream()
        .filter(event -> event.availableCount() >= quantity)
        .filter(event -> PriceQuote.forEvent(event, quantity).total().compareTo(budget) <= 0)
        .min(
            Comparator.comparing((EventSummary event) -> PriceQuote.forEvent(event, quantity).total())
                .thenComparing(EventSummary::startTime));
  }
}
