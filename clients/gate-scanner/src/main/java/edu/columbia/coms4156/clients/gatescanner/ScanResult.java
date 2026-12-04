/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

/**
 * The service's answer to one scan, from {@code POST /v1/validate-ticket}.
 *
 * @param result result code, such as ADMIT or ALREADY_USED
 * @param ticketId scanned ticket
 * @param scanId scan ID this scanner generated
 * @param gate redemption gate, for ADMIT and ALREADY_USED
 * @param redemptionTime redemption time (ADMIT) or first redemption time (ALREADY_USED)
 * @param replayed whether the service returned a stored result for a retried scan
 */
public record ScanResult(
    String result,
    String ticketId,
    String scanId,
    String gate,
    String redemptionTime,
    boolean replayed) {}
