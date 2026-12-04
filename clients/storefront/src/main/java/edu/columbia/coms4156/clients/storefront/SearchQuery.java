/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Filters for {@code GET /v1/events}. Null fields are not sent.
 *
 * @param city city filter
 * @param category category filter
 * @param keyword name keyword
 * @param startDate earliest date (YYYY-MM-DD)
 * @param endDate latest date (YYYY-MM-DD)
 * @param maxPrice highest acceptable price
 */
public record SearchQuery(
    String city,
    String category,
    String keyword,
    String startDate,
    String endDate,
    BigDecimal maxPrice) {

  /** Returns a query with no filters. */
  public static SearchQuery all() {
    return new SearchQuery(null, null, null, null, null, null);
  }

  /** Builds the URL query string for one page of results. */
  String toQueryString(int page, int pageSize) {
    List<String> parts = new ArrayList<>();
    add(parts, "city", city);
    add(parts, "category", category);
    add(parts, "keyword", keyword);
    add(parts, "startDate", startDate);
    add(parts, "endDate", endDate);
    add(parts, "maxPrice", maxPrice == null ? null : maxPrice.toPlainString());
    parts.add("page=" + page);
    parts.add("pageSize=" + pageSize);
    return String.join("&", parts);
  }

  private static void add(List<String> parts, String name, String value) {
    if (value != null && !value.isBlank()) {
      parts.add(name + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8));
    }
  }
}
