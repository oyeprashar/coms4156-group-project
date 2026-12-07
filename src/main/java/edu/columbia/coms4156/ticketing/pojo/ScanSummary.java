/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.pojo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;

/**
 * One scan in a scanner's activity log.
 *
 * @param scanId scan ID sent by the scanner
 * @param ticketId scanned ticket ID
 * @param eventId event ID sent by the scanner
 * @param gateId gate sent by the scanner, if any
 * @param mode VERIFY or REDEEM
 * @param result validation result code
 * @param clientTimestamp scanner clock time, if sent
 * @param serverTime server time the scan was processed
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ScanSummary(
    String scanId,
    String ticketId,
    String eventId,
    String gateId,
    String mode,
    String result,
    OffsetDateTime clientTimestamp,
    OffsetDateTime serverTime) {}
