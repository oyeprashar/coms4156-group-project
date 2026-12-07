/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.ticketing.support;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import edu.columbia.coms4156.ticketing.entity.GateEntity;
import edu.columbia.coms4156.ticketing.entity.TicketEntity;
import edu.columbia.coms4156.ticketing.entity.TicketScanEntity;
import edu.columbia.coms4156.ticketing.repository.GateRepository;
import edu.columbia.coms4156.ticketing.repository.TicketRepository;
import edu.columbia.coms4156.ticketing.repository.TicketScanRepository;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Test doubles for the three repositories used by ticket validation. They are Mockito mocks whose
 * answers read and write plain maps, so a test can make several calls to one service instance and
 * see state carried between them, as with a database. Shared by the unit scenario tests and the
 * class tests.
 */
public final class InMemoryValidationStores {

  private final Map<String, TicketEntity> tickets = new HashMap<>();
  private final Map<String, TicketScanEntity> scans = new LinkedHashMap<>();
  private final Set<String> gates = new HashSet<>();

  private final TicketRepository ticketRepository = mock(TicketRepository.class);
  private final TicketScanRepository scanRepository = mock(TicketScanRepository.class);
  private final GateRepository gateRepository = mock(GateRepository.class);

  /** Creates empty stores and wires the mock answers. */
  public InMemoryValidationStores() {
    lenient()
        .when(ticketRepository.findByIdForUpdate(anyString()))
        .thenAnswer(call -> Optional.ofNullable(tickets.get(call.<String>getArgument(0))));
    lenient()
        .when(ticketRepository.save(any(TicketEntity.class)))
        .thenAnswer(
            call -> {
              TicketEntity ticket = call.getArgument(0);
              tickets.put(ticket.getTicketId(), ticket);
              return ticket;
            });
    lenient()
        .when(scanRepository.findById(anyString()))
        .thenAnswer(call -> Optional.ofNullable(scans.get(call.<String>getArgument(0))));
    lenient()
        .when(scanRepository.saveAndFlush(any(TicketScanEntity.class)))
        .thenAnswer(
            call -> {
              TicketScanEntity scan = call.getArgument(0);
              scans.put(scan.getScanId(), scan);
              return scan;
            });
    lenient()
        .when(gateRepository.existsByGateIdAndVenueVenueId(anyString(), anyString()))
        .thenAnswer(
            call -> gates.contains(gateKey(call.getArgument(0), call.getArgument(1))));
  }

  private static String gateKey(String gateId, String venueId) {
    return gateId + "|" + venueId;
  }

  /**
   * Loads the tickets and gates of a world.
   *
   * @param world test data to load
   */
  public void load(ValidationWorld world) {
    for (TicketEntity ticket : world.tickets()) {
      tickets.put(ticket.getTicketId(), ticket);
    }
    for (GateEntity gate : world.gates()) {
      gates.add(gateKey(gate.getGateId(), gate.getVenue().getVenueId()));
    }
  }

  /** Returns the ticket repository test double. */
  public TicketRepository ticketRepository() {
    return ticketRepository;
  }

  /** Returns the scan repository test double. */
  public TicketScanRepository scanRepository() {
    return scanRepository;
  }

  /** Returns the gate repository test double. */
  public GateRepository gateRepository() {
    return gateRepository;
  }

  /** Returns a stored ticket, or {@code null}. */
  public TicketEntity ticket(String ticketId) {
    return tickets.get(ticketId);
  }

  /** Returns the stored scans in insertion order. */
  public Map<String, TicketScanEntity> scans() {
    return Collections.unmodifiableMap(scans);
  }
}
