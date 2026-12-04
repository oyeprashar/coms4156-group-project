/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import java.math.BigDecimal;
import java.util.List;

/**
 * An order in the storefront's local order book.
 *
 * @param orderId storefront order ID
 * @param reservationId the service's reservation ID
 * @param eventId event ID
 * @param eventName event name
 * @param customerId customer the order belongs to
 * @param quantity tickets ordered
 * @param status HELD, CONFIRMED, CANCELLED, or PAYMENT_DECLINED
 * @param total amount charged (or quoted)
 * @param paymentReference payment reference for confirmed orders
 * @param ticketIds issued ticket IDs for confirmed orders
 * @param note extra detail, such as a decline reason
 */
public record Order(
    String orderId,
    String reservationId,
    String eventId,
    String eventName,
    String customerId,
    int quantity,
    String status,
    BigDecimal total,
    String paymentReference,
    List<String> ticketIds,
    String note) {

  /** Returns a copy with a new status, payment reference, tickets, and note. */
  public Order with(String newStatus, String reference, List<String> tickets, String newNote) {
    return new Order(
        orderId, reservationId, eventId, eventName, customerId, quantity, newStatus, total,
        reference, List.copyOf(tickets), newNote);
  }
}
