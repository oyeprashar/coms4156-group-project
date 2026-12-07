/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The storefront's own price for an order. The ticketing service publishes a price range per
 * event; this storefront sells standard seats at the bottom of the range and adds its own booking
 * fee. Pricing is the storefront's business, not the ticketing service's.
 *
 * @param unitPrice price of one ticket
 * @param quantity number of tickets
 * @param subtotal unit price times quantity
 * @param bookingFee storefront fee
 * @param total amount charged to the card
 * @param currency currency code
 */
public record PriceQuote(
    BigDecimal unitPrice,
    int quantity,
    BigDecimal subtotal,
    BigDecimal bookingFee,
    BigDecimal total,
    String currency) {

  /** Booking fee rate charged on the subtotal (5%). */
  public static final BigDecimal FEE_RATE = new BigDecimal("0.05");

  /** Smallest booking fee per order. */
  public static final BigDecimal MINIMUM_FEE = new BigDecimal("1.50");

  /**
   * Prices an order of standard seats for an event.
   *
   * @param event event being bought
   * @param quantity number of tickets, at least 1
   * @return the quote
   * @throws IllegalArgumentException if quantity is below 1
   */
  public static PriceQuote forEvent(EventSummary event, int quantity) {
    if (quantity < 1) {
      throw new IllegalArgumentException("quantity must be at least 1");
    }
    BigDecimal unit = TicketingApi.orZero(event.minPrice()).setScale(2, RoundingMode.HALF_UP);
    BigDecimal subtotal = unit.multiply(BigDecimal.valueOf(quantity));
    BigDecimal fee = subtotal.multiply(FEE_RATE).setScale(2, RoundingMode.HALF_UP);
    if (fee.compareTo(MINIMUM_FEE) < 0) {
      fee = MINIMUM_FEE;
    }
    return new PriceQuote(unit, quantity, subtotal, fee, subtotal.add(fee), event.currency());
  }
}
