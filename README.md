# Ticketing Service: DROP TABLE TEAMS;

An event ticketing backend inspired by District and BookMyShow, built for COMS 4156
(Advanced Software Engineering). The service owns its events, inventory, reservations, tickets,
and entry scans, and enforces the rules around them:

- **No overselling.** Inventory and reservation changes happen in one transaction, behind row
  locks.
- **Reservation state machine.** `HELD` → `CONFIRMED`, `EXPIRED`, or `CANCELLED`. Invalid
  transitions are rejected.
- **Hold expiry.** A background job releases holds that were never confirmed, so tickets are
  not stuck during high-demand sales.
- **Safe retries.** Idempotency keys (confirm) and scan IDs (ticket validation) make retried
  requests return the original result instead of issuing tickets or admitting people twice.
- **Single-use tickets.** Concurrent scans of one ticket at different gates admit exactly once.

Two independent client programs, a **storefront** and a **gate scanner**, use the API. See
[clients/README.md](clients/README.md).

## Contents

1. [Team](#team-drop-table-teams)
2. [Quick start](#quick-start)
3. [Cloud deployment](#cloud-deployment)
4. [API documentation](#api-documentation) and [call order](#call-order-constraints)
5. [Clients and multiple instances](#clients-and-multiple-client-instances)
6. [Testing](#testing)
7. [Static analysis and style](#static-analysis-and-style-checking)
8. [Continuous integration](#continuous-integration)
9. [Changes from the proposal](#changes-from-the-proposal)
10. [Project structure and configuration](#project-structure-and-configuration-files)
11. [Third-party code](#third-party-code)
12. [Project management](#project-management)
13. [AI usage](#ai-usage)

## Team: DROP TABLE TEAMS;

| Member | UNI | Owned |
| --- | --- | --- |
| Shubham Prashar | sp4540 | Operation 1 (search events) |
| Amelie Dequito | amd2398 | Operation 2 (reserve tickets) |
| Tyra Minnal Vinay | tl3441 | Operation 3 (confirm reservation), service-owned state |
| Aditya Unnikrishnan | au2325 | Operation 4 (ticket validation), client programs, E2E tests, deployment |
| Jun Hong | jyh2138 | Operation 5 (cancel reservation) |
| Madhav Rajkondawar | mr4650 | Tooling, CI, test infrastructure, final submission |

## Quick start

Requirements: **Git**, **JDK 17 or 26**, and **Docker** (for the local PostgreSQL database).
No separate Gradle installation is needed; the first build downloads Gradle and dependencies.

```sh
git clone https://github.com/oyeprashar/coms4156-group-project.git
cd coms4156-group-project

./gradlew clean build                  # compile, all tests, coverage, Checkstyle, SpotBugs, PMD
docker compose up -d postgres          # PostgreSQL 17 on localhost:5433
SEED_DATABASE=always ./gradlew bootRun # start the service and load sample data
```

Look for `Started TicketingApplication`; the API is at `http://localhost:8080`:

```sh
curl "http://localhost:8080/v1/events?city=New%20York"
```

`SEED_DATABASE=always` loads [`db/seed.sql`](src/main/resources/db/seed.sql) on startup: 3
venues, 5 entrance gates, 11 events with start times relative to now (including
`evt_gate_demo`, which starts two hours after seeding so its tickets can be scanned), inventory,
and a sample held reservation `res_demo_001` (customer `cust_001`). The seed is idempotent, and
the service re-runs it every hour (`SEED_REFRESH_INTERVAL`, default `PT1H`) so the demo event
stays upcoming and in stock. You can also load it by hand:
`docker compose exec -T postgres psql -U ticketing -d ticketing < src/main/resources/db/seed.sql`.

Notes:

- On Windows PowerShell, use `.\gradlew.bat`. If macOS/Linux reports `Permission denied`, run
  `chmod +x gradlew`.
- If port 8080 is busy: `PORT=8081 ./gradlew bootRun`.
- The client programs call the deployed cloud service by default. To use your local service,
  pass `--base-url http://localhost:8080` or `export TICKETING_BASE_URL=http://localhost:8080`
  (see [clients/README.md](clients/README.md)).
- If Gradle uses the wrong JDK, set `JAVA_HOME` to your JDK's directory and put
  `$JAVA_HOME/bin` first on `PATH`.
- Build an executable JAR with `./gradlew bootJar` and run it with
  `java -jar build/libs/ticketing-0.0.1-SNAPSHOT.jar`, or build the container with
  `docker build -t ticketing .`.

### IDE setup

Open the repository root as a Gradle project, use the included wrapper, JDK 17 or 26 as the
Gradle JVM, and Java language level 17. Delegate builds and tests to Gradle so Checkstyle,
Mockito, and JaCoCo use the project configuration. VS Code uses the shared
[.vscode/settings.json](.vscode/settings.json) with the Red Hat Java extension: it formats on
save with the project's [Eclipse formatter profile](config/formatter/eclipse-java-google-style.xml)
(Google style, 2-space indentation, 100 columns) and organizes imports to match Checkstyle.
After pulling these settings, run **Developer: Reload Window**. Verify with
`./gradlew checkstyleMain checkstyleTest`.

### Java compatibility

Compilation uses `--release 17`, so code is limited to Java 17 language features and APIs even
when building on JDK 26. CI builds and tests on both Java 17 and 26.

## Cloud deployment

The service is deployed to **Google Cloud Run** with **Cloud SQL for PostgreSQL**:

- **Service URL:** **<https://ticketing-30511452582.us-east1.run.app>** (public; try
  [`/v1/events?city=New York`](https://ticketing-30511452582.us-east1.run.app/v1/events?city=New%20York)). Both client programs call this
  URL by default.
- Container: [`Dockerfile`](Dockerfile). Configuration comes only from environment variables
  ([`application.properties`](src/main/resources/application.properties)). The database
  password is stored in Secret Manager; there are no secrets in the repository.
- Step-by-step instructions (create the database, store the secret, deploy, verify, give the
  mentor access): **[docs/DEPLOYMENT.md](docs/DEPLOYMENT.md)**.

- The seed data (`SEED_DATABASE=always`) is re-run every hour by `SeedDataRefresher`, so the
  demo event `evt_gate_demo` always starts within two hours and can be bought and scanned,
  however long the instance has been running.

**Tests against the deployed service.** `bash scripts/run-e2e.sh --cloud` runs the client E2E
suite (E2E-01 to E2E-15, including separate storefront and scanner processes running at once)
and the Postman collection against the Cloud Run URL, and writes
[reports/e2e-cloud/](reports/e2e-cloud/summary.txt). The CI workflow
[`cloud-e2e.yml`](.github/workflows/cloud-e2e.yml) does the same on every push to `main`, daily,
and on demand.

## API documentation

All endpoints take and return JSON. Every request may include an `X-Client-Id` header
identifying the client instance (see [below](#clients-and-multiple-client-instances)); the
response echoes it. Timestamps are ISO-8601 with an offset, for example
`2026-12-01T19:02:11.123Z`.

| # | Method and path | Purpose | Success |
| --- | --- | --- | --- |
| 1 | `GET /v1/events` | Search upcoming events | 200 |
| 2 | `POST /v1/reservations` | Hold tickets for 10 minutes | 201 |
| 3 | `POST /v1/reservations/{reservationId}/confirm` | Confirm a hold and issue tickets | 200 |
| 4 | `POST /v1/validate-ticket` | Verify or redeem a ticket at an entrance | 200 |
| 4b | `GET /v1/scanners/{scannerId}/scans` | Read one scanner instance's scans | 200 |
| 5 | `POST /v1/reservations/{reservationId}/cancel` | Release a hold | 200 |

A Postman collection with example requests and assertions for every endpoint is in
[`postman/ticketing.postman_collection.json`](postman/ticketing.postman_collection.json).

### Call order constraints

```
GET /v1/events ──► POST /v1/reservations ──► HELD ─┬─► POST …/confirm ──► CONFIRMED ──► tickets
                                                   ├─► POST …/cancel  ──► CANCELLED
                                                   └─► (10 minutes pass) ─► EXPIRED
tickets ──► POST /v1/validate-ticket (VERIFY any number of times) ──► REDEEM once ──► ALREADY_USED
```

- `confirm` and `cancel` need a `reservationId` returned by `POST /v1/reservations`, and the
  same `customerId` that made it. Only a `HELD` reservation can be confirmed or cancelled.
- Never call `cancel` after `confirm` (409 `RESERVATION_ALREADY_CONFIRMED`), or `confirm`
  after `cancel` (409 `RESERVATION_CANCELLED`). After the 10-minute hold window, both return
  409 `RESERVATION_EXPIRED` (the background job or a confirm attempt marks the hold `EXPIRED`
  and returns its tickets to inventory).
- `confirm` may be repeated with the **same** `idempotencyKey` (it returns the same tickets);
  a different key on a confirmed reservation is 409 `ALREADY_CONFIRMED`.
- `POST /v1/validate-ticket` needs a ticket ID issued by `confirm`, and is only `ADMIT`/`VALID`
  inside the event's entry window (24 hours before the start until 12 hours after). `REDEEM`
  succeeds once per ticket. A retry must reuse the same `scanId`; every new physical scan must
  use a new `scanId`.
- `GET /v1/scanners/{scannerId}/scans` reflects earlier `validate-ticket` calls from that
  scanner.

### Common error responses

| Status | When | Body |
| --- | --- | --- |
| 400 | Missing or invalid input | `{"error": "..."}`, or `{"error": "INVALID_REQUEST", "message": "..."}` for Operation 4 |
| 403 | `customerId` does not own the reservation | `{"error": "RESERVATION_NOT_OWNED", "reservationId": "..."}` |
| 404 | Unknown event or reservation | `{"error": "RESERVATION_NOT_FOUND", ...}`, or Spring's standard error body for an unknown event |
| 409 | Request conflicts with current state | `{"error": "<CODE>", ...}`, codes listed per operation |
| 500 | Unexpected server error | Spring's standard error body |

---

### Operation 1: Search events, `GET /v1/events`

Returns upcoming events (start time after now) matching optional filters, with venue, pricing,
and current availability, sorted by start time then event ID. Read-only.

| Query parameter | Type | Description | Default |
| --- | --- | --- | --- |
| `city` | string | Case-insensitive exact city match | all |
| `category` | string | Case-insensitive exact category match | all |
| `startDate` | date `YYYY-MM-DD` | Events on or after this UTC date | none |
| `endDate` | date `YYYY-MM-DD` | Events on or before this UTC date | none |
| `minPrice` | decimal ≥ 0 | Event's price range must reach at least this price | none |
| `maxPrice` | decimal ≥ 0 | Event's price range must start at or below this price | none |
| `keyword` | string | Case-insensitive substring of the event name; `%` and `_` are literal | all |
| `page` | integer ≥ 0 | Zero-based page | `0` |
| `pageSize` | integer 1 to 100 | Events per page | `10` |

Filters are combined with AND. Price filtering uses range overlap.

**200 OK**

```json
{
  "events": [
    {
      "eventId": "evt_001",
      "name": "Coldplay Live",
      "category": "concert",
      "venue": { "venueId": "venue_001", "name": "Madison Square Garden", "city": "New York" },
      "startTime": "2026-12-15T19:00:00Z",
      "ticketAvailability": { "available": true, "availableCount": 842 },
      "priceRange": { "min": 85.00, "max": 240.00, "currency": "USD" }
    }
  ],
  "count": 1
}
```

`count` is the total number of matches across all pages. No matches gives
`{"events": [], "count": 0}` with 200.

| Error | Example | Response |
| --- | --- | --- |
| 400 | `minPrice=300&maxPrice=100` | `{"error": "minPrice cannot exceed maxPrice"}` |
| 400 | `minPrice=-10` | `{"error": "Prices cannot be negative"}` |
| 400 | `startDate=2027-05-01&endDate=2026-11-01` | `{"error": "startDate cannot be after endDate"}` |
| 400 | `page=-1`, `pageSize=0`, `pageSize=101` | `{"error": "Invalid pagination parameters"}` |
| 400 | `page=abc`, `startDate=05-01-2027` | Spring's standard 400 body |

Tables read: `events`, `venues`, `inventory`.

---

### Operation 2: Reserve tickets, `POST /v1/reservations`

Holds tickets for an upcoming event for **10 minutes**. The event's inventory row is locked, the
requested quantity is subtracted, and a `HELD` reservation is stored, all in one transaction, so
two requests cannot get the same last tickets.

**Request body** (all required)

| Field | Type | Description |
| --- | --- | --- |
| `eventId` | string | Event to reserve |
| `quantity` | integer ≥ 1 | Number of tickets |
| `customerId` | string | Customer who will own the reservation |

```bash
curl -X POST http://localhost:8080/v1/reservations -H "Content-Type: application/json" \
  -d '{"eventId": "evt_001", "quantity": 2, "customerId": "cust_456"}'
```

**201 Created**

```json
{
  "reservationId": "res_8c0e1c8e-6a7b-4bb0-9f0d-2f3b1c9a7d10",
  "eventId": "evt_001",
  "quantity": 2,
  "status": "HELD",
  "expiresAt": "2026-12-01T19:12:11.123Z",
  "remainingTickets": 840
}
```

| Status | `error` | When |
| --- | --- | --- |
| 400 | `Invalid reservation request` | Body missing, `eventId`/`customerId` missing or blank, `quantity` ≤ 0 |
| 400 | (Spring standard body) | Malformed JSON or wrong type, e.g. `"quantity": "two"` |
| 404 | (Spring standard body, `"status": 404`) | No event has this ID |
| 409 | `INSUFFICIENT_AVAILABILITY` | Fewer tickets available than requested; body also has `requestedQuantity` and `availableQuantity`; inventory unchanged |
| 409 | `EVENT_ALREADY_STARTED` | The event has started or ended; body has `eventId` |

Tables: `events` (read), `inventory` (locked and decremented), `reservations` (insert).

---

### Operation 3: Confirm reservation, `POST /v1/reservations/{reservationId}/confirm`

Turns a held reservation into issued tickets. The reservation row is locked (`SELECT ... FOR
UPDATE`). If it belongs to the caller and is still `HELD` within its hold window, it is marked
`CONFIRMED` and one ticket per seat is created in the same transaction. Payment is out of scope:
the client's payment reference is stored but not verified.

**Request body** (all required)

| Field | Type | Description |
| --- | --- | --- |
| `customerId` | string | Must own the reservation |
| `paymentReference` | string | Client-supplied payment reference, stored as-is |
| `idempotencyKey` | string | Identifies this confirmation for safe retries |

```bash
curl -X POST http://localhost:8080/v1/reservations/res_demo_001/confirm \
  -H "Content-Type: application/json" \
  -d '{"customerId": "cust_001", "paymentReference": "PAY_123", "idempotencyKey": "demo-key-1"}'
```

**200 OK**

```json
{
  "reservationId": "res_demo_001",
  "eventId": "evt_001",
  "status": "CONFIRMED",
  "tickets": [
    { "ticketId": "tkt_0c9e5b1e-6d0a-4b3f-9f53-1f7a2c4e8d11" },
    { "ticketId": "tkt_7a41d2c8-3e5f-4c6b-8d9a-2b1e0f3c5a77" }
  ],
  "confirmedAt": "2026-12-01T19:05:02.123Z"
}
```

Behaviour:

- **Expired hold:** if the hold window has passed, the reservation is marked `EXPIRED`, its
  tickets go back into inventory, and the request fails. The expiry is saved even though the
  request fails, so tickets are released exactly once.
- **Safe retries:** the same `idempotencyKey` returns the original tickets and time.
- Inventory does not change on confirm, since the tickets were already held.

| Status | `error` | When |
| --- | --- | --- |
| 400 | `customerId, paymentReference, and idempotencyKey are required` | A field is missing or blank |
| 403 | `RESERVATION_NOT_OWNED` | `customerId` does not match |
| 404 | `RESERVATION_NOT_FOUND` | Unknown reservation |
| 409 | `RESERVATION_EXPIRED` | Hold window passed |
| 409 | `RESERVATION_CANCELLED` | Reservation was cancelled |
| 409 | `ALREADY_CONFIRMED` | Already confirmed with a different idempotency key |

Error bodies: `{"error": "RESERVATION_EXPIRED", "reservationId": "res_789"}`. Tables:
`reservations` (update), `tickets` (insert), `inventory` (only when an expired hold is
released).

---

### Operation 4: Validate tickets, `POST /v1/validate-ticket`

Used by entrance scanners. Checks a scanned ticket and, in `REDEEM` mode, marks it used.
Every processed scan returns **HTTP 200 with a result code**; HTTP errors are used only for
malformed requests (400) and scan ID conflicts (409).

**Request body**

| Field | Required | Description |
| --- | --- | --- |
| `ticketId` | yes | Scanned ticket ID |
| `eventId` | yes | Event this entrance is admitting |
| `scannerId` | yes | ID of the scanner instance sending the scan (stored with the scan) |
| `scanId` | yes | Client-generated ID for this scan. Reuse it **only** to retry the same request. |
| `mode` | yes | `REDEEM` (admit and mark used) or `VERIFY` (check only); case-insensitive |
| `reservationId` | no | For group tickets: the ticket must belong to this reservation |
| `gateId` | no | Gate the scanner stands at; must be a gate of the event's venue |
| `clientTimestamp` | no | Scanner clock time, ISO-8601 with offset; stored for auditing only (decisions always use server time) |

All ID fields are 1 to 64 characters after trimming. Blank optional fields count as not sent.

**Checks, in order; the first failure decides the result:**

| # | Check | Result if it fails |
| --- | --- | --- |
| 1 | The ticket exists | `NOT_FOUND` |
| 2 | It is for `eventId` | `WRONG_EVENT` |
| 3 | If `reservationId` was sent, the ticket belongs to it | `WRONG_RESERVATION` |
| 4 | The ticket is not cancelled and its reservation is still `CONFIRMED` | `CANCELLED` |
| 5 | The ticket has not been redeemed (checked in both modes) | `ALREADY_USED` |
| 6 | If `gateId` was sent, the gate is at the event's venue | `WRONG_GATE` |
| 7 | Now is within the entry window: 24 h before start to 12 h after (configurable) | `NOT_YET_VALID` / `EXPIRED` |
| ✓ | All checks pass | `VALID` (VERIFY, ticket unchanged) or `ADMIT` (REDEEM, ticket now used) |

```bash
curl -X POST http://localhost:8080/v1/validate-ticket -H "Content-Type: application/json" \
  -H "X-Client-Id: gate-scanner-msg-north" \
  -d '{"ticketId": "tkt_0c9e...", "eventId": "evt_gate_demo", "scannerId": "msg-north-1",
       "scanId": "msg-north-1-000042", "mode": "REDEEM",
       "clientTimestamp": "2026-12-01T19:44:20.887Z", "gateId": "gate-msg-north"}'
```

**200 OK, `ADMIT`**

```json
{
  "result": "ADMIT",
  "ticketId": "tkt_0c9e...",
  "eventId": "evt_gate_demo",
  "mode": "REDEEM",
  "scanId": "msg-north-1-000042",
  "scannerId": "msg-north-1",
  "gate": "gate-msg-north",
  "serverRedemptionTime": "2026-12-01T19:44:21.002Z",
  "serverTime": "2026-12-01T19:44:21.002Z",
  "replayed": false
}
```

**200 OK, `ALREADY_USED`** (another scan of the same ticket)

```json
{
  "result": "ALREADY_USED",
  "ticketId": "tkt_0c9e...",
  "eventId": "evt_gate_demo",
  "mode": "REDEEM",
  "scanId": "msg-south-2-000007",
  "scannerId": "msg-south-2",
  "gate": "gate-msg-north",
  "firstRedemptionTime": "2026-12-01T19:44:21.002Z",
  "serverTime": "2026-12-01T19:45:03.517Z",
  "replayed": false
}
```

Response fields: `result`, `ticketId`, `eventId`, `mode`, `scanId`, `scannerId`, `serverTime`,
and `replayed` are always present. `gate` and `serverRedemptionTime` appear for `ADMIT`;
`gate` (of the first redemption) and `firstRedemptionTime` appear for `ALREADY_USED`. Other
fields are omitted when they do not apply.

Behaviour:

- **Safe retries:** every scan is stored under its `scanId`. Sending the same `scanId` again
  with the same ticket, event, scanner, mode, gate, and reservation returns the stored result
  with `"replayed": true`. A scanner that lost the response to a successful `ADMIT` gets `ADMIT`
  again, not `ALREADY_USED`.
- **Concurrency:** the ticket row is locked for the whole request, so when several scanners
  redeem the same ticket at once, exactly one gets `ADMIT`.
- **Audit:** the ticket stores the time, gate, and scanner of its redemption, and every scan
  (including rejected ones) is stored in `ticket_scans`.

| Status | `error` | When |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` (`message` names the field) | Body missing or not JSON; required field missing or blank; ID over 64 characters; `mode` not VERIFY/REDEEM; malformed `clientTimestamp` |
| 409 | `SCAN_ID_CONFLICT` (with `scanId` and `message`) | `scanId` already used for a different scan, or two requests with the same new `scanId` arrived at once (retry to get the stored result) |

Tables: `tickets` (locked; updated on ADMIT), `ticket_scans` (insert), `venue_gates`,
`reservations`, `events` (read).

#### Operation 4b: Scanner activity, `GET /v1/scanners/{scannerId}/scans`

Returns what one scanner instance has sent, so a scanner can reconcile its local log at the end
of a shift.

| Parameter | Description | Default |
| --- | --- | --- |
| `scannerId` (path) | Scanner instance ID, 1 to 64 characters | required |
| `eventId` (query) | Only scans for this event | all events |
| `limit` (query) | Number of most recent scans to list, 1 to 500 (totals are not limited) | `50` |

```json
{
  "scannerId": "msg-north-1",
  "eventId": "evt_gate_demo",
  "totalScans": 3,
  "resultCounts": { "ADMIT": 2, "NOT_FOUND": 1 },
  "scans": [
    {
      "scanId": "msg-north-1-000043", "ticketId": "tkt_fake", "eventId": "evt_gate_demo",
      "gateId": "gate-msg-north", "mode": "REDEEM", "result": "NOT_FOUND",
      "clientTimestamp": "2026-12-01T19:46:00Z", "serverTime": "2026-12-01T19:46:00.120Z"
    }
  ]
}
```

A scanner with no scans gets `totalScans: 0` and empty lists. Errors: 400 `INVALID_REQUEST`
for `limit` outside 1 to 500 or not a number, and for a scanner or event ID over 64 characters.

---

### Operation 5: Cancel reservation, `POST /v1/reservations/{reservationId}/cancel`

Releases a `HELD` reservation. The reservation row is locked, its status becomes `CANCELLED`,
and its tickets are added back to inventory with an atomic update, so repeated or concurrent
cancellations can never release tickets twice.

**Request body:** `{"customerId": "cust_001"}` (required)

```bash
curl -X POST http://localhost:8080/v1/reservations/res_demo_001/cancel \
  -H "Content-Type: application/json" -d '{"customerId": "cust_001"}'
```

**200 OK**

```json
{
  "reservationId": "res_demo_001",
  "eventId": "evt_001",
  "status": "CANCELLED",
  "releasedTickets": 2,
  "availableTickets": 844
}
```

| Status | `error` | When |
| --- | --- | --- |
| 400 | `customerId is required` | Body missing, or `customerId` missing or blank (malformed JSON gets Spring's standard 400) |
| 403 | `RESERVATION_NOT_OWNED` | `customerId` does not match |
| 404 | `RESERVATION_NOT_FOUND` | Unknown reservation |
| 409 | `RESERVATION_ALREADY_CONFIRMED` | Already confirmed; tickets were issued, so inventory is unchanged |
| 409 | `RESERVATION_EXPIRED` | Hold window passed, whether or not the background sweep has run yet; tickets are released exactly once |
| 409 | `RESERVATION_ALREADY_CANCELLED` | Already cancelled; inventory is not released a second time |

Example error (409):

```json
{
  "error": "RESERVATION_ALREADY_CANCELLED",
  "message": "The reservation was already cancelled.",
  "reservationId": "res_demo_001"
}
```

Side effects: only a successful cancel (200) changes inventory (+ the reservation's quantity).
Every rejection leaves inventory unchanged, except the stale-hold case, which marks the
reservation `EXPIRED` and releases its tickets once. A `cancel` is only meaningful after `POST
/v1/reservations`, and must not be sent after `confirm`.

Error bodies have the form `{"error": "<CODE>", "message": "<explanation>", "reservationId": "..."}`.
A missing body behaves like a missing `customerId` (400); malformed JSON gets Spring's standard 400.
A `HELD` reservation whose 10-minute window has passed but which the sweep has not yet processed
is marked `EXPIRED`, its tickets are released once, and the request returns 409
`RESERVATION_EXPIRED` (same as confirm). Tables: `reservations` (update), `inventory`
(increment).

### Background job: hold expiry

Every 30 seconds (`HOLD_SWEEP_INTERVAL`), `HoldExpiryService` finds `HELD` reservations whose
`expiresAt` has passed, locks them, marks them `EXPIRED`, and returns their tickets to
inventory. It runs inside the service and has no endpoint.

## Clients and multiple client instances

The [`clients/`](clients/) directory contains two client programs, documented in
**[clients/README.md](clients/README.md)** (what they do, how to build and run them, how to
connect them to the cloud service):

- **Storefront** (search, hold, pay, confirm, cancel, best-price selection, local order book).
- **Gate scanner** (validates and redeems tickets at an entrance, drives a simulated turnstile,
  retries safely, queues scans when offline, reconciles with the service).

They share no code with the service and use only the documented API.

**How the service tells client instances apart.** Many instances of each client can run at once
on different machines:

1. **`X-Client-Id` header.** Each client instance sends a stable ID (generated on first run
   and saved, or set with `--instance` / `--scanner-id`). `ClientIdentificationFilter` adds it to
   every log line for the request (`[client=storefront-1a2b3c4d]`), logs one access line per
   request, and echoes it in the response. Requests can always be traced to the instance that
   sent them.
2. **Data ownership.** Reservations are stored with the `customerId` that made them, and
   confirm and cancel are rejected (403) for anyone else. Scans and redemptions are stored with
   the `scannerId` that sent them, and `GET /v1/scanners/{scannerId}/scans` returns one
   instance's own activity.
3. **Request identity.** Idempotency keys and scan IDs identify individual requests, so a
   retry from one instance is never confused with a new request from another.
4. **Consistency under concurrency.** Row locks guarantee one winner when instances compete
   for the last tickets or for the same ticket at two gates. This is tested with 8 threads,
   with two REST clients, and with two client processes (E2E-07).

## Testing

| Level | Where | Count |
| --- | --- | --- |
| Unit (Mockito test doubles) | `src/test/.../service`, `config`, `entity` | 173 (with class tests) |
| Class tests | `TicketValidationScenarioUnitTest`, `TicketEntityTest`, filter class tests | included above |
| Internal integration (H2) | `src/test/.../integration`, `TicketValidationScenarioIntegrationTest`, `ReservationControllerIntegrationTest` | 46 |
| External integration (PostgreSQL via Testcontainers) | `integration/PostgresIntegrationTest` | 6 |
| API (REST Assured, real HTTP) | `src/test/.../api` | 81 |
| Postman/Newman (local service, and the deployed service) | `postman/` | 18 requests, 24 assertions |
| Client unit tests | `clients/*/src/test` | 55 |
| Client/service end-to-end (local, and the deployed service) | `clients/e2e`, checklist in [docs/E2E_CHECKLIST.md](docs/E2E_CHECKLIST.md) | 15 |

- **Equivalence partitions and boundaries** for every unit and endpoint, with the mapping from
  partitions to tests, the test grouping and shared fixtures, test reuse (one scenario suite run
  with test doubles and with real repositories), and what each integration test integrates:
  **[docs/TESTING.md](docs/TESTING.md)**.
- **End-to-end tests** (automated, plus a manual checklist with exact inputs and expected
  outputs): **[docs/E2E_CHECKLIST.md](docs/E2E_CHECKLIST.md)**.
- **Coverage:** the build fails below 80% line or **80% branch** coverage. Current: **94.9%
  branch**, 98.1% line. Reports: [reports/coverage/index.html](reports/coverage/index.html),
  [reports/summary.txt](reports/summary.txt).

### Running tests

| Command | What it runs |
| --- | --- |
| `./gradlew test` | All service unit, class, integration, and API tests, plus the JaCoCo report |
| `./gradlew check` | `test` plus coverage minimums, Checkstyle, SpotBugs, and PMD |
| `./gradlew -p clients build` | Both clients and their unit tests |
| `bash scripts/run-e2e.sh --cloud` | Client E2E suite and Postman collection against the **deployed Cloud Run service**, writes `reports/e2e-cloud/` |
| `./gradlew -p clients :e2e:cloudTest` | Only the client E2E suite, against the deployed service |
| `bash scripts/run-e2e.sh` | Starts PostgreSQL and the service locally, runs the same tests, writes `reports/e2e/` |
| `bash scripts/run-e2e.sh --base-url URL` | The same tests against any other running service |
| `bash scripts/run-all-tests.sh` | Everything: `clean check`, then the live stage (Newman and client E2E against PostgreSQL), then copies all reports to `reports/` and writes `reports/summary.txt` |
| `bash scripts/run-all-tests.sh --skip-live` | Only the Gradle stage (no Docker or Node.js needed) |

The PostgreSQL integration test needs Docker and is skipped without it. On macOS with Docker
Desktop, enable "Allow the default Docker socket to be used" or export
`DOCKER_HOST=unix://$HOME/.docker/run/docker.sock` and
`TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock`. The live stage also needs Node.js
(for `npx newman`).

Manual API testing: import `postman/ticketing.postman_collection.json` into Postman, plus
`postman/cloud.postman_environment.json` (the deployed service) or
`postman/local.postman_environment.json`, select the environment, and use **Run collection**. Requests run in order, and later requests reuse the
reservation and ticket IDs saved by earlier ones.

## Static analysis and style checking

- **Bug finders:** SpotBugs (max effort) and PMD (bug-finding rule set
  [`config/pmd/bug-rules.xml`](config/pmd/bug-rules.xml)), plus an AI-assisted code review.
  Both tools run in `./gradlew check` and CI and fail the build on any finding. Tools, rule sets,
  disabled checks with reasons, **before/after reports**, and every bug fixed:
  **[docs/STATIC_ANALYSIS.md](docs/STATIC_ANALYSIS.md)**. Reports are in
  [reports/static-analysis/](reports/static-analysis/), [reports/pmd/](reports/pmd/), and
  [reports/spotbugs/](reports/spotbugs/).
- **Style:** Checkstyle 12.3.1 with the **Google Java Style** rule set
  ([`config/checkstyle/checkstyle.xml`](config/checkstyle/checkstyle.xml), vendored from
  [Checkstyle 12.3.1's google_checks.xml](https://github.com/checkstyle/checkstyle/blob/checkstyle-12.3.1/src/main/resources/google_checks.xml)),
  on main and test code, with `maxWarnings = 0`. Reports for the current code:
  [reports/checkstyle/main.html](reports/checkstyle/main.html) and
  [test.html](reports/checkstyle/test.html) (both clean). Rules include two-space indentation,
  a 100-column limit, sorted imports, naming, and Javadoc on public types and methods.
- **Internal documentation:** every package has a `package-info.java`, and public classes and
  methods have Javadoc explaining their behaviour, inputs, and errors.

## Continuous integration

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs on every push, every pull request,
and manually (Actions tab > Run workflow):

| Job | Runs |
| --- | --- |
| `checks` (Java 17 and 26) | `./gradlew --continue check`: unit, class, integration (including PostgreSQL via Testcontainers), and API tests; JaCoCo line and branch minimums; Checkstyle; SpotBugs; PMD |
| `clients` | `./gradlew -p clients build`: both clients and their unit tests |
| `e2e` | Starts PostgreSQL (service container) and the service with seed data, then runs the Postman collection with Newman and the client E2E suite |
| `cloud-e2e` (separate workflow, [`cloud-e2e.yml`](.github/workflows/cloud-e2e.yml)) | The same Newman collection and client E2E suite against the **deployed Cloud Run service**; runs on pushes to `main`, daily, and on demand (not on feature branches, so they never write to the cloud database) |

Each job uploads its reports as artifacts, downloadable from the run's summary page. Reports
from CI runs, including the run for the tagged release, are committed under
[reports/ci/](reports/ci/) (the README there explains how to add them).
To build and test exactly as CI does: `./gradlew --no-daemon --continue check` and
`./gradlew --no-daemon -p clients build`.

## Changes from the proposal

| Proposal | Final implementation | Reason |
| --- | --- | --- |
| Op 4 endpoint `/v1/validate-ticket`; Part 3 says `/v1/ticket-validations` | `/v1/validate-ticket` | The two sections of the proposal disagreed; we kept the Operation 4 definition. |
| Op 4 result codes | Added `WRONG_RESERVATION` and `CANCELLED` | The proposal's check (3) (reservation mismatch) and check (4) (cancelled or released ticket) had no matching code. `EXPIRED` now means only that the entry window has closed. |
| Op 4 gate check | Gates are stored per venue (`venue_gates`); a gate from another venue gives `WRONG_GATE`; `gateId` is optional | Makes "valid gate" checkable by the service. |
| Op 4 retries | `scanId` makes retries return the stored result; added `GET /v1/scanners/{scannerId}/scans` | Part 3 requires scanner calls to be "safe to retry"; the activity endpoint lets scanner instances reconcile and shows per-instance tracking. |
| Op 4 HTTP codes | Decisions return 200 with a result code | Scanners treat every decision the same way; HTTP errors are kept for malformed requests. |
| Client 3 (optional payment service) | Payment orchestration is part of the storefront client | It needs exactly the same endpoints; payment stays out of the service's scope. |
| Op 2 | Rejects events that have already started (409) | Found by static analysis; selling tickets for past events was a bug. |
| Op 5 error codes | Added `RESERVATION_ALREADY_CANCELLED`; `RESERVATION_EXPIRED` now returned (was HTTP 500) | Found by static analysis. |
| Op 5 error bodies and stale holds | Cancel errors include a readable `message`; a missing body gives `customerId is required`; a hold past its expiry is expired and released instead of cancelled | Completes the proposal's "expired reservations are rejected" rule even before the background sweep runs. |
| Service-owned logic "background process releases expired holds" | Implemented as `HoldExpiryService`/`HoldExpiryScheduler` in iteration 2 | It was missing after iteration 1. |
| Unit testing: JUnit 6 | JUnit 6.0.3 (with Mockito, REST Assured, Testcontainers) | As proposed. |

## Project structure and configuration files

```text
.
├── build.gradle, settings.gradle, gradlew*      # Service build (Gradle wrapper)
├── Dockerfile, .dockerignore                   # Cloud Run container
├── compose.yaml                                # Local PostgreSQL 17 (port 5433)
├── .github/workflows/ci.yml                    # CI: checks, clients, e2e (local service)
├── .github/workflows/cloud-e2e.yml             # CI: E2E against the deployed Cloud Run service
├── config/checkstyle/checkstyle.xml            # Google Java Style rules
├── config/pmd/bug-rules.xml                    # PMD bug-finding rules
├── config/spotbugs/exclude.xml                 # SpotBugs exclusions (each justified)
├── config/formatter/eclipse-java-google-style.xml
├── postman/ticketing.postman_collection.json   # Postman/Newman API tests
├── postman/{cloud,local}.postman_environment.json  # baseUrl for the deployed / local service
├── scripts/run-all-tests.sh, run-e2e.sh        # Master test script, E2E runner
├── docs/                                       # TESTING, E2E_CHECKLIST, STATIC_ANALYSIS, DEPLOYMENT
├── reports/                                    # Committed test, coverage, style, analysis, E2E, CI reports
├── clients/                                    # Separate Gradle build: storefront, gate-scanner, e2e
└── src/
    ├── main/java/edu/columbia/coms4156/ticketing/
    │   ├── TicketingApplication.java
    │   ├── config/        # Clock bean, X-Client-Id filter, hold-expiry and seed-refresh jobs
    │   ├── controller/    # HTTP routes and error mapping
    │   ├── service/       # Business logic, domain errors, admission window
    │   ├── entity/        # JPA entities (venues, gates, events, inventory, reservations, tickets, scans)
    │   ├── repository/    # Spring Data JPA repositories
    │   └── pojo/          # Request/response records
    ├── main/resources/application.properties, db/seed.sql
    └── test/java/edu/columbia/coms4156/ticketing/
        ├── support/       # Shared fixtures and test doubles
        ├── service/, config/, entity/   # Unit and class tests
        ├── integration/   # Internal and external integration tests
        ├── controller/    # MockMvc integration test (Operation 3)
        └── api/           # REST Assured API tests
```

| Configuration file | Configures |
| --- | --- |
| `build.gradle` | Dependencies, Java 17 release, Mockito agent, JaCoCo line/branch minimums, Checkstyle, SpotBugs, PMD |
| `src/main/resources/application.properties` | Database (env vars), seeding and seed refresh interval, entry window, hold sweep interval, log format |
| `src/test/resources/application.properties` | In-memory H2 for tests; background job off |
| `config/checkstyle/checkstyle.xml`, `config/pmd/bug-rules.xml`, `config/spotbugs/exclude.xml` | Style and bug-finder rules |
| `compose.yaml` | Local PostgreSQL |
| `Dockerfile` | Container image |
| `.github/workflows/ci.yml`, `.github/workflows/cloud-e2e.yml` | CI jobs (local service); E2E against the deployed service |
| `postman/ticketing.postman_collection.json` | Postman requests, assertions, variables |
| `postman/cloud.postman_environment.json`, `postman/local.postman_environment.json` | `baseUrl` for the deployed and the local service |
| `clients/settings.gradle`, `clients/build.gradle` | Client build |
| `clients/e2e/build.gradle` | E2E target: `test` (URL given with `-Pe2e.baseUrl`) and `cloudTest` (the Cloud Run URL) |
| `.editorconfig`, `.vscode/settings.json` | Editor formatting |

## Third-party code

No third-party source code is copied into the application or test code. Libraries (Spring Boot,
Hibernate, PostgreSQL JDBC, Cloud SQL socket factory, JUnit, Mockito, REST Assured,
Testcontainers, H2, Jackson) are fetched by Gradle from Maven Central and are not stored in the
repository. These third-party files are included:

| File | Source | Notes |
| --- | --- | --- |
| `config/checkstyle/checkstyle.xml` | [Checkstyle 12.3.1 `google_checks.xml`](https://github.com/checkstyle/checkstyle/blob/checkstyle-12.3.1/src/main/resources/google_checks.xml) | LGPL-2.1, unmodified rules |
| `config/formatter/eclipse-java-google-style.xml` | [Google style guide Eclipse profile](https://github.com/google/styleguide/blob/eaa0a05ec282e893ba314f1e6aeb9ef9f6674249/eclipse-java-google-style.xml) | Adapted (blank-line rules) |
| `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar` | [Gradle wrapper](https://docs.gradle.org/current/userguide/gradle_wrapper.html), Gradle 9.8.1 | Generated by `gradle wrapper` |
| `config/pmd/bug-rules.xml` | References rules from [PMD 7.28.0](https://pmd.github.io/) categories | Written by us; rules come from PMD |

## Project management

Tasks are tracked on our GitHub Projects board, with an issue or task per piece of work, each
assigned to the team member doing it, and linked pull requests that another member reviews
before merging to `main` (protected branch):

**Task board:** [Project Milestones](https://github.com/oyeprashar/coms4156-group-project/milestones) (accessible to our mentor).

## AI usage

This project uses AI tools to help with code generation, documentation, and testing. The team
reviewed and validated all AI-generated content for accuracy, security, and compliance with the
project requirements.

**How AI-generated code is marked.** Every file written or substantially edited by an AI tool
starts with a comment naming the tool and model, for example
`/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */`. Smaller
AI-written changes inside human-written files are marked with a comment at the change. The same
applies to test code, scripts, configuration, and documentation. Files without such a marking
were written by team members, possibly with AI help as described below.

### Tools used

- **Aditya Unnikrishnan:** ChatGPT Codex for code generation and documentation assistance.
   Model used: GPT-6 Astra \
   01a13cf6-ea07-77a3-8cf0-395c9d26c937 (Project setup)
   Context: 31% left (178,327 used / 258K)

   01a17933-fd53-7cf1-a373-fd493e531d29 (Test compliance and documentation coverage)
   Context: 38% left (159,537 used / 258K)

   Codex acquired through free student offer from OpenAI.

   **Second iteration: Claude Code (VS Code extension), model Claude Opus 5.5**
   (`claude-opus-5-5`), through Aditya's own Anthropic account.
   Session `2bcb87cf-c128-43fb-98c4-a6b739b58f3a`.
   Total tokens: `184.0k / 1.0M tokens (18%)`.

   Prompt (summary): "Implement Operation 4 (ticket validation) from our proposal according to
   the second-iteration rubric; add the separate, non-frontend clients described in Part 3 so
   that they use the API to run part of their own program; record all AI usage; and fix any
   missing documentation." The full proposal, the Operation 4 section, and the assignment text
   with its rubric were attached.

   What Claude did, all reviewed by Aditya:
   - Implemented Operation 4 (`TicketController`, `TicketValidationService`,
     `AdmissionPolicy`, `ScanMode`, `ValidationResult`, gate and scan entities and repositories)
     and the scanner activity endpoint.
   - Implemented the missing hold-expiry background job and the `X-Client-Id` filter.
   - Ran PMD and an AI code review, then fixed the bugs found (see docs/STATIC_ANALYSIS.md).
   - Wrote unit, class, integration (H2 and PostgreSQL), and API tests; shared fixtures; and the
     partition documentation.
   - Wrote the storefront and gate-scanner clients, their unit tests, and the E2E suite, the
     runner script, and the checklist.
   - Wrote the Dockerfile, deployment guide, and CI jobs, and rewrote this README.
   - Made the seed data relative to the current time.
   - After deployment: diagnosed the Cloud Run startup failure from the logs (a placeholder left
     in `DB_URL`) and rewrote the deployment guide to prevent it. Prompt (summary): "Now that
     the URL is deployed on GCP, I need new tests with the service URLs and the clients should
     call this service instead of localhost." Claude made the clients default to the Cloud Run
     URL, added the `cloudTest` task, `run-e2e.sh --cloud`, Postman environments, the
     `cloud-e2e.yml` workflow, E2E-13 to E2E-15 (`MultiProcessClientE2eTest`), and
     `SeedDataRefresher` (with its PostgreSQL test), which fixes demo data going stale on a
     long-running cloud instance.

  Claude code acquired through Aditya's personal Anthropic account. The team reviewed and validated all AI-generated content for accuracy, security, and compliance with the project requirements.

- **Jun Hong:** Claude Sonnet 5.5 for code generation and documentation assistance.

  Cumulative Tokens: ~700k (every back and forth, resending context)

  Unique Content Tokens: ~105k (counting all messages just once without re-reading context)

  Used Claude to generate an outline of Operation 5, and then I reviewed and revised it.
  After I started coding following the outline, I asked Claude for assistance if I was stuck
  and also to double check my work. Claude generated the unit tests after I reviewed their plan.
  Lastly, Claude also generated my part of the README after I input all the necessary information.

  **Second iteration (Claude Sonnet 5.5 in Antigravity):** Claude finished Operation 5, which I 
  reviewed and ran (`./gradlew check`): a client-readable `message` for every cancel error 
  (`CancellationError`, controller handler); a missing request body now returns the `customerId is 
  required` 400; cancelling a hold past its expiry now marks it `EXPIRED` and returns 409 instead of 
  cancelling; a missing inventory row is an explicit error rather than `-1`; three new unit tests in
  `ReservationCancelServiceTest`; two new API tests in `ApiPartitionsTest`; and `docs/TESTING.md` updates. 

  Second-iteration tokens (approximate): ~200k cumulative, ~45k unique content.

- **Madhav Rajkondawar:** Claude Code for testing/tooling, setup, and the master test script.
   Model used: Claude Opus 5.5 \
   4bbebf75-926e-4ce0-a5bb-dc0f22b7fbe6 (Testing tools, API tests, and master test script)
   Context: 85% left (154,500 used / 1M)

   I leveraged Claude to add the general tools from the proposal as well as the associated files
   needed to take care of the testing. I also added the test script which checks all the flows and
   API testing then added to the README document for all my changes. I used Claude's assistance on
   these and reviewed the changes after they were made as well as added to them where needed.
   Claude Pro Subscription has been utilized to achieve this.

- **Shubham Prashar:** ChatGPT and Cursor for implementation planning, code review, unit testing, and documentation assistance.

  Cumulative Tokens: ~450k

  Unique Content Tokens: ~70k

  Used AI to plan and break down Operation 1 (Event Search) into smaller implementation tasks.
  I reviewed the suggested approach before implementing the controller and service logic.
  I also used AI to troubleshoot issues, review code quality, and identify potential edge cases.
  Finally, I used AI to assist with unit tests, Checkstyle fixes, and documentation, reviewing the
  generated output for correctness.

- **Amelie Dequito:** ChatGPT (GPT-6) for implementation planning, code generation, debugging, unit testing, and documentation assistance.

  Used ChatGPT to help implement Operation 2 (Reserve Tickets API), including controlled endpoints, reservation logic, and exception handling.
  Also used AI to fix compilation errors, resolve merge conflicts, and develop unit tests.
  Reviewed and adjusted generated code and verified functionality through Gradle tests.

  Access: ChatGPT subscription.

  Total tokens: ~350k

- **Tyra Minnal Vinay:** Claude for implementation outline planning, debugging, unit testing, and documentation assistance.

  Context Tokens: ~220k used of 1M

  Used Claude to help plan how to implement Operation 3 from our proposal, then reviewed approach and coordinated reservation table logic with Amelie. Also used AI to fix compilation errors, debug a CI failure and assist with unit tests.
  Reviewed changes before generating a Pull request.
