/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.api;

import static io.restassured.RestAssured.given;

import edu.columbia.coms4156.ticketing.support.TestDatabase;
import edu.columbia.coms4156.ticketing.support.ValidationWorld;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Shared setup for REST Assured API test classes: starts the service on a random port, resets
 * the database, and loads the standard {@link ValidationWorld}. Subclasses send real HTTP requests
 * through {@link #client(String)}, which sets the {@code X-Client-Id} header so tests can act as
 * several client instances.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class ApiTestSupport {

  @LocalServerPort private int port;
  @Autowired private EntityManager entityManager;
  @Autowired private TransactionTemplate transactionTemplate;

  protected RequestSpecification api;
  protected ValidationWorld world;

  @BeforeEach
  void setUpApi() {
    api = new RequestSpecBuilder().setPort(port).setContentType(ContentType.JSON).build();
    world = new ValidationWorld(OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
    transactionTemplate.executeWithoutResult(
        status -> {
          TestDatabase.clear(entityManager);
          world.entitiesInInsertOrder().forEach(entityManager::persist);
        });
  }

  /** Starts a request as one client instance. */
  protected RequestSpecification client(String clientId) {
    return given(api).header("X-Client-Id", clientId);
  }

  /** Reserves tickets through the API and returns the reservation ID. */
  protected String reserve(String clientId, String eventId, int quantity, String customerId) {
    return client(clientId)
        .body(
            """
            {"eventId": "%s", "quantity": %d, "customerId": "%s"}
            """
                .formatted(eventId, quantity, customerId))
        .post("/v1/reservations")
        .then()
        .statusCode(201)
        .extract()
        .path("reservationId");
  }

  /** Confirms a reservation through the API and returns the first issued ticket ID. */
  protected String confirmFirstTicket(String clientId, String reservationId, String customerId) {
    return client(clientId)
        .body(
            """
            {"customerId": "%s", "paymentReference": "PAY", "idempotencyKey": "key-%s"}
            """
                .formatted(customerId, reservationId))
        .post("/v1/reservations/{id}/confirm", reservationId)
        .then()
        .statusCode(200)
        .extract()
        .path("tickets[0].ticketId");
  }
}
