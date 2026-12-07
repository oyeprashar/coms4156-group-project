/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Unit tests for the storefront's own business rules: pricing, selection, and payment. */
class StorefrontLogicTest {

  private static EventSummary event(String id, String minPrice, int available, String start) {
    return new EventSummary(id, id, "concert", "Venue", "New York", start, available,
        new BigDecimal(minPrice), new BigDecimal("500"), "USD");
  }

  @ParameterizedTest
  @CsvSource({
    "100.00, 2, 200.00, 10.00, 210.00",
    "10.00, 1, 10.00, 1.50, 11.50",   // fee below the minimum is raised to 1.50
    "30.00, 1, 30.00, 1.50, 31.50",   // 5% = 1.50 exactly
    "85.00, 3, 255.00, 12.75, 267.75"
  })
  void quotesStandardSeatsWithBookingFee(
      String unit, int quantity, String subtotal, String fee, String total) {
    PriceQuote quote = PriceQuote.forEvent(event("e", unit, 10, "t"), quantity);

    assertEquals(new BigDecimal(subtotal), quote.subtotal());
    assertEquals(new BigDecimal(fee), quote.bookingFee());
    assertEquals(new BigDecimal(total), quote.total());
  }

  @Test
  void quoteRejectsQuantityBelowOne() {
    assertThrows(IllegalArgumentException.class,
        () -> PriceQuote.forEvent(event("e", "10", 10, "t"), 0));
  }

  @Test
  void selectorPicksCheapestEventWithEnoughTicketsInBudget() {
    List<EventSummary> events = List.of(
        event("cheap_sold_out", "20.00", 1, "2027-01-01"),
        event("pricey", "200.00", 100, "2027-01-01"),
        event("best", "50.00", 10, "2027-02-01"),
        event("same_price_earlier", "50.00", 10, "2027-01-15"));

    assertEquals("same_price_earlier",
        EventSelector.cheapestWithinBudget(events, 2, new BigDecimal("300")).orElseThrow()
            .eventId());
    // 2 x 50 + 5 fee = 105: a budget of 104.99 fits nothing, 105.00 fits.
    assertTrue(EventSelector.cheapestWithinBudget(events, 2, new BigDecimal("104.99")).isEmpty());
    assertTrue(EventSelector.cheapestWithinBudget(events, 2, new BigDecimal("105.00")).isPresent());
  }

  @ParameterizedTest
  @ValueSource(strings = {"4242424242424242", "4242 4242 4242 4242", "5555555555554444"})
  void approvesValidCards(String card) {
    PaymentProcessor.PaymentResult result =
        new PaymentProcessor().charge(card, new BigDecimal("100"));

    assertTrue(result.approved());
    assertTrue(result.reference().startsWith("PAY_"));
  }

  @ParameterizedTest
  @CsvSource({
    "4242424242424241, 10, INVALID_CARD_NUMBER",
    "abc, 10, INVALID_CARD_NUMBER",
    "42424242424, 10, INVALID_CARD_NUMBER",
    "4000000000000002, 10, CARD_DECLINED",
    "4242424242424242, 2000.01, OVER_CARD_LIMIT"
  })
  void declinesBadCharges(String card, String amount, String reason) {
    PaymentProcessor.PaymentResult result =
        new PaymentProcessor().charge(card, new BigDecimal(amount));

    assertFalse(result.approved());
    assertEquals(reason, result.declineReason());
  }

  @Test
  void approvesChargeExactlyAtCardLimit() {
    assertTrue(new PaymentProcessor().charge("4242424242424242", new BigDecimal("2000.00"))
        .approved());
  }
}
