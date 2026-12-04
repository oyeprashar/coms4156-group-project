/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * A simulated card processor owned by the storefront. Payment is out of scope for the ticketing
 * service (it only stores a payment reference), so the storefront takes payment itself before it
 * confirms a hold, and releases the hold if payment fails.
 *
 * <p>Rules, modelled on common test-card conventions: the card number must pass the Luhn check,
 * {@value #DECLINED_CARD} is always declined, and charges above {@link #CARD_LIMIT} are declined.
 */
public class PaymentProcessor {

  /** Card number that is always declined. */
  public static final String DECLINED_CARD = "4000000000000002";

  /** Largest single charge approved. */
  public static final BigDecimal CARD_LIMIT = new BigDecimal("2000.00");

  /**
   * Charges a card.
   *
   * @param cardNumber card number, spaces allowed
   * @param amount amount to charge
   * @return approval with a payment reference, or a decline with a reason
   */
  public PaymentResult charge(String cardNumber, BigDecimal amount) {
    String digits = cardNumber == null ? "" : cardNumber.replace(" ", "");
    if (!passesLuhn(digits)) {
      return PaymentResult.declined("INVALID_CARD_NUMBER");
    }
    if (DECLINED_CARD.equals(digits)) {
      return PaymentResult.declined("CARD_DECLINED");
    }
    if (amount.compareTo(CARD_LIMIT) > 0) {
      return PaymentResult.declined("OVER_CARD_LIMIT");
    }
    String reference = "PAY_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    return new PaymentResult(true, reference, null);
  }

  /** Returns whether a digit string of 12 to 19 digits passes the Luhn checksum. */
  static boolean passesLuhn(String digits) {
    if (!digits.matches("\\d{12,19}")) {
      return false;
    }
    int sum = 0;
    boolean doubleIt = false;
    for (int i = digits.length() - 1; i >= 0; i--) {
      int digit = digits.charAt(i) - '0';
      if (doubleIt) {
        digit *= 2;
        if (digit > 9) {
          digit -= 9;
        }
      }
      sum += digit;
      doubleIt = !doubleIt;
    }
    return sum % 10 == 0;
  }

  /**
   * Outcome of a charge.
   *
   * @param approved whether the charge succeeded
   * @param reference payment reference for approved charges
   * @param declineReason reason for declined charges
   */
  public record PaymentResult(boolean approved, String reference, String declineReason) {

    static PaymentResult declined(String reason) {
      return new PaymentResult(false, null, reason);
    }
  }
}
