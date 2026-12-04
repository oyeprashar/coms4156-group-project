/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The storefront instance's own record of orders, saved as JSON in its data directory. Each
 * instance keeps its own book, so two storefronts on different machines track their own sales.
 */
public class OrderBook {

  private final Path file;
  private final ObjectMapper json =
      new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
  private final Map<String, Order> orders = new LinkedHashMap<>();

  /**
   * Opens (or creates) the order book in a directory.
   *
   * @param dataDir storefront instance data directory
   */
  public OrderBook(Path dataDir) {
    this.file = dataDir.resolve("orders.json");
    if (Files.exists(file)) {
      try {
        List<Order> saved = json.readValue(file.toFile(), new TypeReference<List<Order>>() {});
        saved.forEach(order -> orders.put(order.orderId(), order));
      } catch (IOException exception) {
        throw new UncheckedIOException("Cannot read " + file, exception);
      }
    }
  }

  /** Adds or replaces an order and saves the book. */
  public void save(Order order) {
    orders.put(order.orderId(), order);
    try {
      Files.createDirectories(file.getParent());
      json.writeValue(file.toFile(), new ArrayList<>(orders.values()));
    } catch (IOException exception) {
      throw new UncheckedIOException("Cannot write " + file, exception);
    }
  }

  /** Finds an order by storefront order ID or by reservation ID. */
  public Optional<Order> find(String orderOrReservationId) {
    Order byOrder = orders.get(orderOrReservationId);
    if (byOrder != null) {
      return Optional.of(byOrder);
    }
    return orders.values().stream()
        .filter(order -> order.reservationId().equals(orderOrReservationId))
        .findFirst();
  }

  /** Returns all orders, oldest first. */
  public List<Order> all() {
    return List.copyOf(orders.values());
  }
}
