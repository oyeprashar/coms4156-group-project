/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.pojo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;

/**
 * Response body for {@code GET /v1/scanners/{scannerId}/scans}: what one scanner instance has
 * sent to the service.
 *
 * @param scannerId scanner instance the activity belongs to
 * @param eventId event filter, if one was given
 * @param totalScans number of scans recorded for the scanner (and event, if given)
 * @param resultCounts number of scans per result code
 * @param scans most recent scans, newest first, up to the requested limit
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ScannerActivityResponse(
    String scannerId,
    String eventId,
    long totalScans,
    Map<String, Long> resultCounts,
    List<ScanSummary> scans) {}
