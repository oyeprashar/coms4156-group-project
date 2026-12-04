/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.pojo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;

/**
 * Response body for {@code POST /v1/validate-ticket}. Fields that do not apply to a result are
 * left out of the JSON.
 *
 * @param result validation result code, such as ADMIT or ALREADY_USED
 * @param ticketId scanned ticket ID
 * @param eventId event ID sent by the scanner
 * @param mode VERIFY or REDEEM
 * @param scanId scan ID sent by the scanner
 * @param scannerId scanner instance that sent the scan
 * @param gate gate of the redemption, for ADMIT and ALREADY_USED when known
 * @param serverRedemptionTime server time the ticket was redeemed, for ADMIT
 * @param firstRedemptionTime time of the earlier redemption, for ALREADY_USED
 * @param serverTime server time the scan was first processed
 * @param replayed {@code true} if this is a stored result returned for a retried scan ID
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TicketValidationResponse(
    String result,
    String ticketId,
    String eventId,
    String mode,
    String scanId,
    String scannerId,
    String gate,
    OffsetDateTime serverRedemptionTime,
    OffsetDateTime firstRedemptionTime,
    OffsetDateTime serverTime,
    boolean replayed) {}
