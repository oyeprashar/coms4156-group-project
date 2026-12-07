# Testing: equivalence partitions, test mapping, and test organization

<!-- AI Generated (Claude Code, Claude Opus 5.5), reviewed and edited by Aditya Unnikrishnan. -->

This file documents every test level for the service: how the tests are grouped, which
equivalence partitions (valid and invalid, with boundaries below/at/above) are defined for
each unit and each endpoint, and which tests cover each partition. Partition IDs (for example
`U-VAL-2` or `A4-4`) also appear as comments in the test code.

All service tests run with `./gradlew test` (and in CI on every push). Paths below are relative
to `src/test/java/edu/columbia/coms4156/ticketing/`.

## 1. How the tests are organized

| Level | Classes | Test doubles / shared fixtures |
| --- | --- | --- |
| Unit | `service/*Test`, `config/*Test`, `entity/TicketEntityTest` | Mockito `@Mock` repositories, fixed `Clock`, Spring `MockHttpServletRequest`/`MockFilterChain` |
| Class | `service/TicketValidationScenarioUnitTest`, `entity/TicketEntityTest`, `config/ClientIdentificationFilterTest` (class section) | `support/InMemoryValidationStores`: Mockito mocks whose answers read and write maps, so several calls on one object share state |
| Internal integration | `service/TicketValidationScenarioIntegrationTest`, `integration/*IntegrationTest` (except Postgres), `controller/ReservationControllerIntegrationTest` | Real Spring context, real repositories, H2 database |
| External integration | `integration/PostgresIntegrationTest` | Real PostgreSQL 17 (Testcontainers) and the real `db/seed.sql` file |
| API | `api/TicketingApiTest`, `api/ApiPartitionsTest`, `api/TicketValidationApiTest` | Service on a random port; real HTTP with REST Assured; shared base class `api/ApiTestSupport` |
| End-to-end (clients) | `clients/e2e/.../ClientServiceE2eTest`, `MultiProcessClientE2eTest` | Real client programs (in the test JVM, and as separate processes) against the **deployed Cloud Run service** (`:e2e:cloudTest`, `run-e2e.sh --cloud`) or a local one; see [E2E_CHECKLIST.md](E2E_CHECKLIST.md) |

Shared fixtures used across test classes (in `support/`):

- `ValidationWorld`: one standard data set (two venues with gates; events whose start times
  put them inside, before, and after the entry window; confirmed and cancelled reservations;
  valid, used, cancelled, and released tickets). It is built relative to "now" so it never goes
  stale, and is used by unit, class, integration, and API tests.
- `InMemoryValidationStores`: stateful test doubles for the three repositories used by ticket
  validation.
- `TestDatabase.clear(...)`: shared teardown that empties every table in foreign-key order.
  Every Spring test calls it in `@BeforeEach`, because Spring caches contexts and test classes
  that share a context share the same H2 database.

### Test reuse: replacing test doubles with real objects

`service/TicketValidationScenarios` is an abstract class holding 21 validation scenarios. It is
run twice:

| Runner | Repositories | Purpose |
| --- | --- | --- |
| `TicketValidationScenarioUnitTest` | `InMemoryValidationStores` (Mockito test doubles) | Class test of `TicketValidationService` |
| `TicketValidationScenarioIntegrationTest` | Real `TicketRepository`, `TicketScanRepository`, `GateRepository` on H2 | Internal integration of service + repositories + JPA mappings + row locks |

`PostgresIntegrationTest` repeats the purchase-and-entry flow and the concurrent-redemption
check from these suites on PostgreSQL instead of H2.

### What each integration test integrates

| Test class | Integrates |
| --- | --- |
| `TicketValidationScenarioIntegrationTest` | `TicketValidationService` + `TicketRepository` / `TicketScanRepository` / `GateRepository` + JPA entities + H2 |
| `TicketControllerIntegrationTest` | `ClientIdentificationFilter` + `TicketController` + Jackson JSON mapping + service + H2 (status codes, omitted null fields, error bodies, `X-Client-Id` header) |
| `ConcurrentRedemptionIntegrationTest` | `TicketValidationService` + the pessimistic row lock in `TicketRepository.findByIdForUpdate` + the database, with 8 threads |
| `HoldExpiryIntegrationTest` | `HoldExpiryService` + `ReservationService` (confirm/cancel) sharing the reservations and inventory tables |
| `HoldExpirySchedulerIntegrationTest` | Spring's task scheduler + `HoldExpiryScheduler` + `HoldExpiryService` (own H2 database) |
| `ReservationControllerIntegrationTest` | `ReservationController` + `ReservationService` + repositories + H2 (confirm endpoint) |
| `PostgresIntegrationTest` (external) | PostgreSQL 17 (Testcontainers): Hibernate schema, `db/seed.sql` (at startup and re-run by `SeedDataRefresher`), case-insensitive search and `LIKE` escaping, `FOR UPDATE` locks, `timestamptz` comparisons |

`PostgresIntegrationTest` is skipped when Docker is not available. GitHub Actions runners have
Docker, so it always runs in CI. On macOS with Docker Desktop, either enable "Allow the default
Docker socket to be used" (Settings > Advanced) or export
`DOCKER_HOST=unix://$HOME/.docker/run/docker.sock` and
`TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock` before running Gradle.

## 2. Unit equivalence partitions

### `ScanMode.parse(String)`: `service/ScanModeTest`

| ID | Partition | Example inputs | Expected | Test |
| --- | --- | --- | --- | --- |
| U-MODE-1 | Valid, exact | `VERIFY`, `REDEEM` | matching mode | `parsesValidModes` |
| U-MODE-2 | Valid, other case or padded | `verify`, `Redeem`, `"  REDEEM  "` | matching mode | `parsesValidModes` |
| U-MODE-3 | Invalid, missing | `null`, `""`, `"   "` | `IllegalArgumentException` | `rejectsMissingMode` |
| U-MODE-4 | Invalid, unknown | `SCAN`, `REDEEMED`, `VERIFY REDEEM`, `1` | `IllegalArgumentException` | `rejectsUnknownMode` |

### `AdmissionPolicy.check(start, now)`: `service/AdmissionPolicyTest`

Window: `start - 24h` to `start + 12h`, both ends included.

| ID | Partition | Boundary values (ns from start) | Expected | Test |
| --- | --- | --- | --- | --- |
| U-WINDOW-1 | Before opening | −24h−1ns, −7 days | `NOT_YET_VALID` | `checksTimeAgainstWindow` |
| U-WINDOW-2 | Inside window | −24h (at), −24h+1ns (above), 0, +12h−1ns, +12h (at) | open (empty) | `checksTimeAgainstWindow` |
| U-WINDOW-3 | After closing | +12h+1ns, +7 days | `EXPIRED` | `checksTimeAgainstWindow` |
| U-WINDOW-4 | Zero-length window | start−1ns, start, start+1ns | not yet / open / expired | `zeroLengthWindowOnlyAdmitsAtStart` |
| U-WINDOW-5 | Invalid configuration | negative durations | `IllegalArgumentException` | `rejectsNegativeDurations` |

### `ValidationResult.isAccepted()`: `service/ValidationResultTest`

| Partition | Values | Test |
| --- | --- | --- |
| Accepting | `VALID`, `ADMIT` | `acceptingResults` |
| Rejecting | all other 8 codes | `rejectingResults` |

### `TicketValidationService.validateTicket(request)`

Input partitions: `service/TicketValidationServiceTest` (mocks). Decision partitions:
`TicketValidationScenarios` (run with test doubles and with real repositories).

| ID | Input | Partition | Boundary / examples | Expected | Test |
| --- | --- | --- | --- | --- | --- |
| U-VAL-1 | body | missing | `null` | 400 (`IllegalArgumentException`) | `rejectsNullRequest` |
| U-VAL-2 | `ticketId`, `eventId`, `scannerId`, `scanId` (required) | missing | `null`, `""`, `"   "` | `"<field> is required"` | `rejectsMissingRequiredIds` |
| U-VAL-3 | every ID field | length | 1 (valid), 64 (at max, valid), 65 (above, invalid) | 65 rejected | `acceptsIdsOfOneAndSixtyFourCharacters`, `rejectsIdsLongerThan64Characters` |
| U-VAL-4 | every ID field | padded | `"  tkt_1  "` | trimmed | `trimsIds` |
| U-VAL-5 | `reservationId`, `gateId` (optional) | absent | `null`, `""`, `"  "` | treated as not sent | `treatsBlankOptionalIdsAsAbsent` |
| U-VAL-6 | `mode` | invalid | `SCAN` | 400 | `rejectsUnknownMode` (+ U-MODE) |
| U-VAL-7 | `clientTimestamp` | valid | `…Z`, `…-04:00`, absent | stored / `null` | `storesValidClientTimestamps`, `storesClientTimestampWithOffset`, `acceptsMissingClientTimestamp` |
| U-VAL-8 | `clientTimestamp` | invalid | no offset, date only, `yesterday`, epoch number | 400 | `rejectsMalformedClientTimestamps` |
| U-VAL-9 | server time | from server clock, not client | client `2020-…` | server time = clock | `usesServerClockForServerTime` |
| U-VAL-10 | `scanId` | new, but a concurrent insert wins | DB unique-key error | 409 with cause kept | `concurrentInsertOfSameScanIdIsConflict` |
| U-VAL-11 | `scanId` | reused with any field changed | ticket, event, scanner, mode, gate, reservation | 409 | `replayWithChangedFieldConflicts`, `reusedScanIdForAnotherTicketConflicts` |
| U-VAL-12 | `scanId` | exact retry | same payload | stored result, `replayed=true` | `identicalReplayReturnsStoredResult`, `retriedScanReturnsStoredResult` |
| D-1 | ticket | does not exist | `tkt_missing` | `NOT_FOUND` | `unknownTicketIsNotFound` |
| D-2 | ticket vs `eventId` | other event | | `WRONG_EVENT` | `ticketForAnotherEventIsWrongEvent` |
| D-3 | `reservationId` | matches / differs | | accepted / `WRONG_RESERVATION` | `matchingReservationIsAccepted`, `ticketFromAnotherReservationIsWrongReservation` |
| D-4 | ticket state | ticket cancelled; reservation released | | `CANCELLED` | `cancelledTicketIsRejected`, `ticketOfReleasedReservationIsRejected` |
| D-5 | ticket state | already redeemed (REDEEM and VERIFY) | | `ALREADY_USED` + first time and gate | `secondRedeemReturnsAlreadyUsedWithFirstRedemption`, `verifyUsedTicketReturnsAlreadyUsed` |
| D-6 | `gateId` | absent / own venue / other venue / unknown | | ADMIT / ADMIT / `WRONG_GATE` / `WRONG_GATE` | `redeemWithoutGateAdmits`, `redeemValidTicketAdmitsAndMarksUsed`, `gateAtAnotherVenueIsWrongGate`, `unknownGateIsWrongGate` |
| D-7 | time | before / after entry window | | `NOT_YET_VALID` / `EXPIRED` | `ticketBeforeEntryOpensIsNotYetValid`, `ticketAfterEntryClosesIsExpired` |
| D-8 | `mode` on valid ticket | VERIFY / REDEEM | | `VALID` (unchanged) / `ADMIT` (redeemed) | `verifyValidTicketReturnsValidWithoutRedeeming`, `redeemValidTicketAdmitsAndMarksUsed` |
| D-9 | check order | event before state; used before gate; gate before window | | first failing check wins | `wrongEventIsCheckedBeforeCancellation`, `alreadyUsedIsCheckedBeforeGate`, `gateIsCheckedBeforeAdmissionWindow` |
| D-10 | concurrency | 8 scanners redeem one ticket at once | | exactly 1 `ADMIT` | `ConcurrentRedemptionIntegrationTest`, `PostgresIntegrationTest.rowLockAdmitsOnceOnPostgres` |

### `TicketValidationService.getScannerActivity(scannerId, eventId, limit)`

| ID | Input | Partitions and boundaries | Test |
| --- | --- | --- | --- |
| U-ACT-1 | `limit` | invalid: `MIN_VALUE`, −1, 0 (below), 501 (above), `MAX_VALUE`; valid: 1 (at min), 50, 500 (at max) | `rejectsLimitsOutsideOneTo500`, `acceptsLimitsFromOneTo500` |
| U-ACT-2 | `scannerId` | missing (`null`, `""`, blank); 65 characters | `rejectsMissingScannerId`, `rejectsLongScannerAndEventIds` |
| U-ACT-3 | `eventId` | blank = no filter; totals are summed | `unfilteredActivityAggregatesCounts` |
| U-ACT-4 | `eventId` | present: event-specific queries; 65 characters rejected | `filteredActivityUsesEventQueries`, `rejectsLongScannerAndEventIds` |
| U-ACT-5 | scanner | unknown: empty result, not an error | `unknownScannerHasNoActivity` |

### `ClientIdentificationFilter`: `config/ClientIdentificationFilterTest`

| ID | Partition | Examples | Expected | Test |
| --- | --- | --- | --- | --- |
| U-CLIENT-1 | header missing | `null`, `""`, `"   "` | `anonymous` | `missingHeaderIsAnonymous` |
| U-CLIENT-2 | valid | `storefront-7f3c9a2e`, `a` (1 char), 64 chars, padded | the trimmed ID | `validHeaderIsUsed`, `sixtyFourCharacterIdIsValidAndSixtyFiveIsNot` |
| U-CLIENT-3 | invalid | 65 chars, space, newline, `<script>`, emoji | `invalid` | `invalidHeaderIsReplaced`, `sixtyFourCharacterIdIsValidAndSixtyFiveIsNot` |
| U-CLIENT-4 | logging context | normal request; handler throws | ID set during request, removed after | `putsClientIdInContextDuringRequestAndEchoesIt`, `clearsContextWhenHandlerFails` |

### `HoldExpiryService.expireHolds()` and `HoldExpiryScheduler`

| Partition | Test |
| --- | --- |
| No overdue holds: nothing changes | `HoldExpiryServiceTest.noExpiredHoldsDoesNothing` |
| Several overdue holds: each expired, saved, then released, in that order | `HoldExpiryServiceTest.expiresEachOverdueHoldAndReleasesItsTickets` |
| Boundary: hold ending 1 second ago (expired) vs. in 9 minutes (kept) | `HoldExpiryIntegrationTest.expiresOnlyOverdueHoldsAndReleasesTheirTickets` |
| Second run releases nothing more | `HoldExpiryIntegrationTest.runningAgainReleasesNothingMore` |
| Scheduler delegates each run | `HoldExpirySchedulerTest.eachRunExpiresHolds` |

### `SeedDataRefresher.refresh()` (re-runs `db/seed.sql`): `PostgresIntegrationTest`

The seed is PostgreSQL SQL, so this is tested against PostgreSQL rather than with mocks.

| ID | Partition | Boundary / example | Expected | Test |
| --- | --- | --- | --- | --- |
| U-SEED-1 | Demo event already started | start = now − 20h | moved to now + 2h | `seedRefreshKeepsDemoEventUpcomingAndInStock` |
| U-SEED-2 | Demo stock at the threshold | 100 left (at) | unchanged (100 of 500) | `seedRefreshKeepsDemoEventUpcomingAndInStock` |
| U-SEED-3 | Demo stock below the threshold | 99 left (below) | restocked to 500; total 500 → 901, so 401 sold stay sold | `seedRefreshKeepsDemoEventUpcomingAndInStock` |
| U-SEED-4 | Existing data | reservations present | none removed | `seedRefreshKeepsDemoEventUpcomingAndInStock` |

### Operations 1, 2, 3, 5 (units written in the first iteration)

| Unit | Partitions | Tests |
| --- | --- | --- |
| `EventService.searchEvents` | page −1 (invalid) / 0 (valid); pageSize 0, 101 (invalid) / 100 (valid); start after end (invalid) / equal (valid); negative prices (invalid) / 0 (valid); min > max (invalid) / min = max (valid) | `EventServiceTest` (10 tests) |
| `ReservationService.reserveTickets` | null request; null/blank eventId and customerId; quantity −2, 0 (invalid), exact availability (valid), availability+1 (409); unknown event (404); missing inventory; **event already started (409, new)**; event starting in 1 minute (valid) | `ReservationServiceTest` |
| `ReservationService.confirmReservation` | missing fields; unknown; other customer; HELD before/after expiry; EXPIRED; CANCELLED; CONFIRMED same key / different key | `ReservationServiceTest`, `ReservationControllerIntegrationTest` |
| `ReservationService.cancelReservation` | missing/blank customer; unknown; other customer; CONFIRMED; **EXPIRED and CANCELLED (409, fixed bug)**; HELD within window (valid); **HELD past `expiresAt` before the sweep runs (marked EXPIRED, tickets released once, 409 `RESERVATION_EXPIRED`)**; **missing inventory row (`IllegalStateException`)**; every `CancellationError` has a non-blank client message | `ReservationCancelServiceTest` (`cancelHeldReservationPastExpiryMarksExpiredAndReleasesOnce`, `cancelFailsClearlyWhenInventoryRowIsMissing`, `everyCancellationErrorHasNonBlankMessage`) |

## 3. API (endpoint) equivalence partitions

All API tests send real HTTP requests to the service on a random port.

### A1: `GET /v1/events`: `api/ApiPartitionsTest$SearchEvents`, `api/TicketingApiTest`

| ID | Input | Valid partitions (boundaries) | Invalid partitions (boundaries) | Tests |
| --- | --- | --- | --- | --- |
| A1-1 | no filters | only upcoming events | – | `noFiltersReturnsUpcomingEventsOnly` |
| A1-2 | `page`, `pageSize` | page 0, 2, 3 (past the end → empty); pageSize 1, 100 | page −1, `abc`; pageSize 0, 101 | `validPagination`, `invalidPagination` |
| A1-3 | `minPrice`, `maxPrice` | 0; min = max = 150; 150.01 (above range → 0 results); 49.99 / 50 | −0.01, −1, min 100 > max 99.99 | `validPrices`, `invalidPrices`, `searchWithInvalidPriceRangeIsRejected` |
| A1-4 | `startDate`, `endDate` | (covered by unit tests) | start after end; wrong format | `invalidAndMalformedDates` |
| A1-5 | `city`, `category`, `keyword` | case-insensitive match; no match; `%` and `_` treated literally | – | `textFilters`, `searchFindsEventWithAvailability` |

### A2: `POST /v1/reservations`: `api/ApiPartitionsTest$ReserveTickets`, `api/TicketingApiTest`

| ID | Input | Valid | Invalid | Tests |
| --- | --- | --- | --- | --- |
| A2-1 | `quantity` | 1 (at min), 50 (= available) → 201 | −1, 0 → 400; 51 (available+1) → 409 `INSUFFICIENT_AVAILABILITY` | `nonPositiveQuantityIsRejected`, `quantityUpToAvailabilityIsHeld`, `quantityAboveAvailabilityConflicts`, `overbookingIsRejected` |
| A2-2 | `eventId`, `customerId`, body | existing upcoming event | missing / blank IDs, `quantity: "two"` → 400; unknown event → 404; started event → 409 `EVENT_ALREADY_STARTED` | `invalidBodiesAreRejected`, `unknownEventIsNotFound`, `startedEventIsNotOnSale`, `reservingUnknownEventReturnsNotFound` |

### A3: `POST /v1/reservations/{id}/confirm`: `api/ApiPartitionsTest$ConfirmReservation`

| ID | Input | Partitions | Tests |
| --- | --- | --- | --- |
| A3-1 | body fields | each of `customerId`, `paymentReference`, `idempotencyKey` missing; blank customer → 400 | `missingFieldsAreRejected` |
| A3-2 | reservation / owner / state | unknown → 404; other customer → 403; cancelled → 409; expired → 409 | `stateAndOwnershipErrors`, `confirmingExpiredHoldIsRejected` |
| A3-3 | `idempotencyKey` | same key → same tickets; new key → 409 `ALREADY_CONFIRMED` | `idempotencyKeyPartitions`, `reserveThenConfirmIssuesOneTicketPerSeat` |

### A4: `POST /v1/validate-ticket`: `api/TicketValidationApiTest`

| ID | Partition | Tests |
| --- | --- | --- |
| A4-1 | Full lifecycle across endpoints: reserve → confirm → VERIFY → REDEEM → REDEEM from a second scanner (persisted state) | `ticketBoughtThroughApiIsVerifiedThenRedeemedOnce` |
| A4-2 | Every result code: `NOT_FOUND`, `WRONG_EVENT`, `CANCELLED`, `ALREADY_USED`, `NOT_YET_VALID`, `EXPIRED`, `VALID` (lower-case `verify`), `ADMIT` | `returnsEachResultCode` |
| A4-3 | Optional fields: `WRONG_RESERVATION`, `WRONG_GATE` | `optionalReservationAndGateAreChecked` |
| A4-4 | Invalid requests → 400 `INVALID_REQUEST`: empty body, each required field missing, unknown mode, bad timestamp, blank ticket ID, not JSON | `invalidRequestsAreRejected` |
| A4-5 | ID length 64 (valid) / 65 (invalid) | `idLengthBoundary` |
| A4-6 | Same scan ID retried → replay; reused for another ticket → 409 `SCAN_ID_CONFLICT` | `retriedScanIsReplayedAndReusedScanIdConflicts` |
| A4-7 | Multiple client instances: two scanners race for one ticket → one `ADMIT`, one `ALREADY_USED` | `twoScannerInstancesRacingForOneTicket` |

### A5: `POST /v1/reservations/{id}/cancel`: `api/ApiPartitionsTest$CancelReservation`, `api/TicketingApiTest`

| ID | Partitions | Tests |
| --- | --- | --- |
| A5-1 | `customerId` missing or blank → 400 | `missingCustomerIsRejected` |
| A5-2 | HELD → 200 and inventory restored; cancelling again → 409 `RESERVATION_ALREADY_CANCELLED` (was HTTP 500) | `cancelOnceThenRejectRepeat`, `reserveThenCancelReleasesTickets` |
| A5-3 | unknown → 404; other customer → 403; confirmed → 409 | `stateAndOwnershipErrors` |
| A5-4 | Error bodies contain `error`, a readable `message`, and `reservationId`; missing body → 400 `customerId is required` ; malformed JSON → 400; none of these change the reservation (stale-hold partition is covered by the unit tests above) | `errorBodiesIncludeReadableMessage`, `missingOrMalformedBodyIsRejectedWithoutSideEffects`, `ReservationCancelServiceTest` |

### A6: `GET /v1/scanners/{scannerId}/scans`: `api/TicketValidationApiTest`

| ID | Partitions | Tests |
| --- | --- | --- |
| A6-1 | Scans attributed to the scanner instance that sent them; with and without `eventId`; `limit` caps the list but not the totals | `activityIsTrackedPerScannerInstance` |
| A6-2 | `limit` 0, 501, −5, `abc` → 400; 1 and 500 → 200; unknown scanner → empty | `activityRejectsInvalidLimits`, `activityAcceptsBoundaryLimits` |

## 4. Bugs found by testing and fixed

| Found by | Bug | Fix |
| --- | --- | --- |
| Client E2E run | Setting `spring.jpa.open-in-view=false` made every event search return HTTP 500 (`LazyInitializationException`), because the controller reads lazy venues after the service's transaction ends. H2 tests missed it because the test `application.properties` replaces the main one. | Setting removed; the Spring default is kept. |
| Full-suite run | The PostgreSQL test's cached Spring context outlived its container, so JVM shutdown hung for about 20 minutes. | `@DirtiesContext` closes the context while the container is running. |
| SpotBugs (new code) | `AdmissionPolicy` constructor could throw on a non-final class (`CT_CONSTRUCTOR_THROW`). | Class made `final`. |
| PMD (new code) | `ScanConflictException` dropped the database exception's stack trace. | Cause preserved. |

Bugs found by static analysis in the first-iteration code are listed in
[STATIC_ANALYSIS.md](STATIC_ANALYSIS.md).

## 5. Coverage

`./gradlew check` fails if line **or branch** coverage drops below 80%. At the time of writing,
the full suite has 306 service tests (none skipped when Docker is available) with **94.9% branch
coverage** (205/216) and 98.1% line coverage (658/671). See [reports/coverage/index.html](../reports/coverage/index.html) and
[reports/summary.txt](../reports/summary.txt).
