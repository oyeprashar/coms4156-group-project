/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.pojo;

/**
 * Request body for {@code POST /v1/validate-ticket}. Fields are strings so the service can return
 * one consistent error format for every invalid value.
 *
 * @param ticketId scanned ticket ID (required)
 * @param eventId event the scanner is admitting people to (required)
 * @param reservationId reservation the ticket should belong to, for group tickets (optional)
 * @param scannerId identifier of the scanner instance sending the scan (required)
 * @param scanId client-generated ID for this scan; reuse it only when retrying (required)
 * @param mode VERIFY or REDEEM, case-insensitive (required)
 * @param clientTimestamp scanner clock time as an ISO-8601 date-time with offset (optional)
 * @param gateId gate the scan was made at (optional)
 */
public record TicketValidationRequest(
    String ticketId,
    String eventId,
    String reservationId,
    String scannerId,
    String scanId,
    String mode,
    String clientTimestamp,
    String gateId) {}
