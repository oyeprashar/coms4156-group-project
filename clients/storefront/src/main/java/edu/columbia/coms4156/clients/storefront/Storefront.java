/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * The storefront's order workflow. It combines the ticketing service (inventory and holds) with
 * storefront-owned steps: pricing, payment, and the local order book.
 *
 * <p>Checkout order: hold tickets, charge the card, then confirm the hold; if the charge is
 * declined, release the hold right away so the tickets go back on sale.
 */
public class Storefront {

  private final TicketingApi api;
  private final PaymentProcessor payments;
  private final OrderBook orders;

  /**
   * Creates the workflow.
   *
   * @param api ticketing service client
   * @param payments card processor
   * @param orders local order book
   */
  public Storefront(TicketingApi api, PaymentProcessor payments, OrderBook orders) {
    this.api = api;
    this.payments = payments;
    this.orders = orders;
  }

  /** Searches events. */
  public List<EventSummary> search(SearchQuery query) {
    return api.searchAll(query);
  }

  /** Looks up one upcoming event by ID through the search endpoint. */
  public EventSummary findEvent(String eventId) {
    return api.searchAll(SearchQuery.all()).stream()
        .filter(event -> event.eventId().equals(eventId))
        .findFirst()
        .orElseThrow(
            () -> new ApiException(404, "EVENT_NOT_FOUND", "No upcoming event " + eventId));
  }

  /**
   * Holds tickets without paying and records a HELD order.
   *
   * @return the new order
   */
  public Order hold(EventSummary event, int quantity, String customerId) {
    PriceQuote quote = PriceQuote.forEvent(event, quantity);
    TicketingApi.Hold hold = api.reserve(event.eventId(), quantity, customerId);
    Order order =
        new Order(
            "ord_" + UUID.randomUUID().toString().substring(0, 8),
            hold.reservationId(),
            event.eventId(),
            event.name(),
            customerId,
            quantity,
            "HELD",
            quote.total(),
            null,
            List.of(),
            "hold expires " + hold.expiresAt());
    orders.save(order);
    return order;
  }

  /**
   * Pays for a HELD order and confirms it, or releases the hold if payment is declined.
   *
   * @return the order, CONFIRMED or PAYMENT_DECLINED
   */
  public Order checkout(Order order, String cardNumber) {
    if (!"HELD".equals(order.status())) {
      throw new IllegalStateException("Order " + order.orderId() + " is " + order.status());
    }
    PaymentProcessor.PaymentResult payment = payments.charge(cardNumber, order.total());
    if (!payment.approved()) {
      api.cancel(order.reservationId(), order.customerId());
      Order declined =
          order.with("PAYMENT_DECLINED", null, List.of(), payment.declineReason()
              + "; hold released");
      orders.save(declined);
      return declined;
    }
    // The order ID is the idempotency key, so a retried confirm returns the same tickets.
    List<String> tickets =
        api.confirm(
            order.reservationId(), order.customerId(), payment.reference(), order.orderId());
    Order confirmed = order.with("CONFIRMED", payment.reference(), tickets, null);
    orders.save(confirmed);
    return confirmed;
  }

  /** Holds, pays, and confirms in one step. */
  public Order buy(EventSummary event, int quantity, String customerId, String cardNumber) {
    return checkout(hold(event, quantity, customerId), cardNumber);
  }

  /**
   * Buys the cheapest matching event that fits the budget.
   *
   * @return the order
   * @throws ApiException with code NO_MATCH if nothing qualifies
   */
  public Order buyBest(
      SearchQuery query, int quantity, BigDecimal budget, String customerId, String cardNumber) {
    EventSummary best =
        EventSelector.cheapestWithinBudget(api.searchAll(query), quantity, budget)
            .orElseThrow(
                () ->
                    new ApiException(
                        0, "NO_MATCH", "No event has " + quantity + " tickets within " + budget));
    return buy(best, quantity, customerId, cardNumber);
  }

  /** Releases a HELD order's tickets and marks it CANCELLED. */
  public Order cancel(Order order) {
    api.cancel(order.reservationId(), order.customerId());
    Order cancelled = order.with("CANCELLED", null, List.of(), "released by storefront");
    orders.save(cancelled);
    return cancelled;
  }

  public OrderBook getOrders() {
    return orders;
  }
}
