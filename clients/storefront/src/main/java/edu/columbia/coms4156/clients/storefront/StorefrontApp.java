/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Command-line entry point for the storefront client.
 *
 * <pre>
 * storefront [--base-url URL] [--instance ID] [--data-dir DIR] COMMAND [options]
 *   search   [--city C] [--category C] [--keyword K] [--from DATE] [--to DATE] [--max-price P]
 *   buy      --event ID --qty N --customer ID --card NUMBER
 *   best     --qty N --budget AMOUNT --customer ID --card NUMBER [search filters]
 *   hold     --event ID --qty N --customer ID
 *   checkout --order ID --card NUMBER
 *   cancel   --order ID
 *   orders
 *   export   --order ID --file PATH     (writes ticket IDs, one per line, for a gate scanner)
 * </pre>
 *
 * <p>The base URL is {@code --base-url}, else {@code TICKETING_BASE_URL}, else the deployed
 * cloud service ({@link #DEFAULT_BASE_URL}).
 */
public final class StorefrontApp {

  /** The deployed ticketing service on Google Cloud Run, used when no URL is given. */
  public static final String DEFAULT_BASE_URL = "https://ticketing-30511452582.us-east1.run.app";

  private StorefrontApp() {}

  /**
   * Picks the service URL: the {@code --base-url} option, else the {@code TICKETING_BASE_URL}
   * environment variable, else {@link #DEFAULT_BASE_URL} (the cloud deployment). Pass
   * {@code --base-url http://localhost:8080} to use a service running on this machine.
   *
   * @param option value of {@code --base-url}, or {@code null}
   * @param environment value of {@code TICKETING_BASE_URL}, or {@code null}
   * @return the URL to call
   */
  static String resolveBaseUrl(String option, String environment) {
    if (option != null && !option.isBlank()) {
      return option.trim();
    }
    if (environment != null && !environment.isBlank()) {
      return environment.trim();
    }
    return DEFAULT_BASE_URL;
  }

  /**
   * Runs the program and exits with its status code.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    System.exit(run(args, System.out));
  }

  /**
   * Runs one command.
   *
   * @param args command-line arguments
   * @param out where to print results
   * @return 0 on success, 1 on a service or business error, 2 on a usage error
   */
  public static int run(String[] args, PrintStream out) {
    Map<String, String> options = new HashMap<>();
    String command = null;
    for (int i = 0; i < args.length; i++) {
      if (args[i].startsWith("--")) {
        if (i + 1 >= args.length) {
          out.println("Missing value for " + args[i]);
          return 2;
        }
        options.put(args[i].substring(2), args[++i]);
      } else if (command == null) {
        command = args[i];
      } else {
        out.println("Unexpected argument: " + args[i]);
        return 2;
      }
    }
    if (command == null) {
      out.println("Usage: storefront COMMAND [options]; commands: search, buy, best, hold,"
          + " checkout, cancel, orders, export");
      return 2;
    }

    String baseUrl = resolveBaseUrl(options.get("base-url"), System.getenv("TICKETING_BASE_URL"));
    Path dataDir =
        Path.of(
            options.getOrDefault(
                "data-dir", System.getProperty("user.home") + "/.ticketing-storefront"));
    String instanceId = ClientIdentity.resolve(options.get("instance"), dataDir);
    Storefront storefront =
        new Storefront(
            new TicketingApi(baseUrl, instanceId), new PaymentProcessor(), new OrderBook(dataDir));

    try {
      return execute(command, options, storefront, out);
    } catch (ApiException exception) {
      out.println("ERROR " + exception.getErrorCode() + ": " + exception.getMessage());
      return 1;
    } catch (IllegalArgumentException | IllegalStateException exception) {
      out.println("ERROR " + exception.getMessage());
      return 2;
    }
  }

  private static int execute(
      String command, Map<String, String> options, Storefront storefront, PrintStream out) {
    switch (command) {
      case "search" -> {
        List<EventSummary> events = storefront.search(query(options));
        out.printf("%-14s %-28s %-9s %-24s %-26s %6s %s%n",
            "EVENT", "NAME", "CATEGORY", "VENUE", "STARTS", "LEFT", "FROM");
        for (EventSummary e : events) {
          out.printf("%-14s %-28s %-9s %-24s %-26s %6d %s %s%n",
              e.eventId(), e.name(), e.category(), e.venueName() + ", " + e.city(),
              e.startTime(), e.availableCount(), e.minPrice(), e.currency());
        }
        out.println(events.size() + " event(s)");
        return 0;
      }
      case "buy" -> {
        EventSummary event = storefront.findEvent(require(options, "event"));
        return report(storefront.buy(event, quantity(options), require(options, "customer"),
            require(options, "card")), out);
      }
      case "best" -> {
        BigDecimal budget = new BigDecimal(require(options, "budget"));
        return report(storefront.buyBest(query(options), quantity(options), budget,
            require(options, "customer"), require(options, "card")), out);
      }
      case "hold" -> {
        EventSummary event = storefront.findEvent(require(options, "event"));
        return report(storefront.hold(event, quantity(options), require(options, "customer")),
            out);
      }
      case "checkout" -> {
        return report(storefront.checkout(order(storefront, options), require(options, "card")),
            out);
      }
      case "cancel" -> {
        return report(storefront.cancel(order(storefront, options)), out);
      }
      case "orders" -> {
        for (Order order : storefront.getOrders().all()) {
          out.printf("%s %-16s %-14s %-12s qty=%d total=%s tickets=%s%n",
              order.orderId(), order.status(), order.eventId(), order.customerId(),
              order.quantity(), order.total(), order.ticketIds());
        }
        return 0;
      }
      case "export" -> {
        Order order = order(storefront, options);
        Path file = Path.of(require(options, "file"));
        try {
          Files.write(file, order.ticketIds(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
          out.println("ERROR cannot write " + file + ": " + exception.getMessage());
          return 1;
        }
        out.println("Wrote " + order.ticketIds().size() + " ticket ID(s) to " + file);
        return 0;
      }
      default -> throw new IllegalArgumentException("Unknown command: " + command);
    }
  }

  private static int report(Order order, PrintStream out) {
    out.println("ORDER " + order.orderId() + " " + order.status());
    out.println("  reservation " + order.reservationId() + " for " + order.eventName()
        + " (" + order.eventId() + "), customer " + order.customerId());
    out.println("  quantity " + order.quantity() + ", total " + order.total());
    if (order.paymentReference() != null) {
      out.println("  payment " + order.paymentReference());
    }
    for (String ticket : order.ticketIds()) {
      out.println("  TICKET " + ticket);
    }
    if (order.note() != null) {
      out.println("  note: " + order.note());
    }
    return "PAYMENT_DECLINED".equals(order.status()) ? 1 : 0;
  }

  private static SearchQuery query(Map<String, String> options) {
    String maxPrice = options.get("max-price");
    return new SearchQuery(
        options.get("city"), options.get("category"), options.get("keyword"),
        options.get("from"), options.get("to"),
        maxPrice == null ? null : new BigDecimal(maxPrice));
  }

  private static Order order(Storefront storefront, Map<String, String> options) {
    String id = require(options, "order");
    return storefront.getOrders().find(id)
        .orElseThrow(() -> new IllegalArgumentException("No order " + id + " in this storefront"));
  }

  private static int quantity(Map<String, String> options) {
    try {
      return Integer.parseInt(require(options, "qty"));
    } catch (NumberFormatException exception) {
      throw new IllegalArgumentException("--qty must be a whole number", exception);
    }
  }

  private static String require(Map<String, String> options, String name) {
    String value = options.get(name);
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("--" + name + " is required");
    }
    return value;
  }
}
