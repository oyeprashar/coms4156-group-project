/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.storefront;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tests of the checkout workflow against a stub service. */
class StorefrontWorkflowTest {

  @TempDir Path dataDir;

  private StubService service;
  private Storefront storefront;
  private final EventSummary event = new EventSummary("evt_1", "Show", "concert", "MSG",
      "New York", "2027-01-01T00:00:00Z", 10, new BigDecimal("40.00"), new BigDecimal("90.00"),
      "USD");

  @BeforeEach
  void setUp() {
    service = new StubService();
    service.on("POST /v1/reservations", r -> new StubService.Reply(201,
        "{\"reservationId\":\"res_1\",\"eventId\":\"evt_1\",\"quantity\":2,\"status\":\"HELD\","
            + "\"expiresAt\":\"2027-01-01T00:10:00Z\",\"remainingTickets\":8,\"extra\":true}"));
    service.on("POST /v1/reservations/res_1/cancel", r -> new StubService.Reply(200,
        "{\"reservationId\":\"res_1\",\"status\":\"CANCELLED\",\"availableTickets\":10}"));
    storefront = new Storefront(new TicketingApi(service.url(), "storefront-test"),
        new PaymentProcessor(), new OrderBook(dataDir));
  }

  @AfterEach
  void tearDown() {
    service.close();
  }

  @Test
  void approvedPaymentConfirmsAndStoresTickets() {
    service.on("POST /v1/reservations/res_1/confirm", r -> new StubService.Reply(200,
        "{\"status\":\"CONFIRMED\",\"tickets\":[{\"ticketId\":\"t1\"},{\"ticketId\":\"t2\"}]}"));

    Order order = storefront.buy(event, 2, "cust", "4242424242424242");

    assertEquals("CONFIRMED", order.status());
    assertEquals(List.of("t1", "t2"), order.ticketIds());
    assertEquals(new BigDecimal("84.00"), order.total());
    assertEquals("storefront-test", service.requests().get(0).clientId());
    // The order book survives a restart.
    assertEquals("CONFIRMED", new OrderBook(dataDir).find("res_1").orElseThrow().status());
  }

  @Test
  void declinedPaymentReleasesHold() {
    Order order = storefront.buy(event, 2, "cust", PaymentProcessor.DECLINED_CARD);

    assertEquals("PAYMENT_DECLINED", order.status());
    assertTrue(service.requests().stream()
        .anyMatch(r -> r.path().equals("/v1/reservations/res_1/cancel")));
    assertTrue(service.requests().stream().noneMatch(r -> r.path().endsWith("/confirm")));
  }

  @Test
  void confirmIsRetriedWithSameIdempotencyKeyAfterServerError() {
    AtomicInteger calls = new AtomicInteger();
    service.on("POST /v1/reservations/res_1/confirm", r -> calls.incrementAndGet() == 1
        ? new StubService.Reply(503, "{}")
        : new StubService.Reply(200, "{\"tickets\":[{\"ticketId\":\"t1\"}]}"));

    Order order = storefront.buy(event, 1, "cust", "4242424242424242");

    assertEquals("CONFIRMED", order.status());
    List<String> confirmBodies = service.requests().stream()
        .filter(r -> r.path().endsWith("/confirm")).map(StubService.Request::body).toList();
    assertEquals(2, confirmBodies.size());
    assertEquals(confirmBodies.get(0), confirmBodies.get(1));
  }

  @Test
  void serviceErrorsAreReportedWithTheirCode() {
    service.on("POST /v1/reservations", r -> new StubService.Reply(409,
        "{\"error\":\"INSUFFICIENT_AVAILABILITY\",\"requestedQuantity\":20}"));

    ApiException exception =
        assertThrows(ApiException.class, () -> storefront.hold(event, 20, "cust"));

    assertEquals(409, exception.getStatus());
    assertEquals("INSUFFICIENT_AVAILABILITY", exception.getErrorCode());
  }

  @Test
  void searchReadsEveryPage() {
    AtomicInteger page = new AtomicInteger();
    service.on("GET /v1/events", r -> page.getAndIncrement() == 0
        ? new StubService.Reply(200, "{\"events\":[" + item("a") + "],\"count\":2}")
        : new StubService.Reply(200, "{\"events\":[" + item("b") + "],\"count\":2}"));

    List<EventSummary> events = storefront.search(SearchQuery.all());

    assertEquals(List.of("a", "b"), events.stream().map(EventSummary::eventId).toList());
  }

  private static String item(String id) {
    return "{\"eventId\":\"" + id + "\",\"name\":\"N\",\"venue\":{\"name\":\"V\",\"city\":\"C\"},"
        + "\"ticketAvailability\":{\"availableCount\":3},"
        + "\"priceRange\":{\"min\":10,\"max\":20,\"currency\":\"USD\"}}";
  }

  @Test
  void unreachableServiceIsReported() {
    service.close();

    ApiException exception =
        assertThrows(ApiException.class, () -> storefront.search(SearchQuery.all()));

    assertEquals("UNREACHABLE", exception.getErrorCode());
  }
}
