/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import java.math.BigDecimal;

/**
 * An event as the storefront sees it, built from one item of {@code GET /v1/events}.
 *
 * @param eventId event ID
 * @param name event name
 * @param category event category
 * @param venueName venue name
 * @param city venue city
 * @param startTime start time as sent by the service (ISO-8601)
 * @param availableCount tickets currently available
 * @param minPrice lowest ticket price
 * @param maxPrice highest ticket price
 * @param currency price currency
 */
public record EventSummary(
    String eventId,
    String name,
    String category,
    String venueName,
    String city,
    String startTime,
    int availableCount,
    BigDecimal minPrice,
    BigDecimal maxPrice,
    String currency) {}
