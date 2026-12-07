# Static analysis: tools, rule sets, and before/after results

<!-- AI Generated (Claude Code, Claude Opus 5.5), reviewed and edited by Aditya Unnikrishnan. -->

Three techniques that find bugs without running the code are applied to the service
(`src/main`). The first two run automatically in `./gradlew check` and in CI, and fail the build
on any finding.

| Technique | Version | Rule set | Configuration |
| --- | --- | --- | --- |
| SpotBugs | 4.10.5 (Gradle plugin 6.5.13) | All default detectors, `effort = MAX`, default confidence threshold | `build.gradle`, exclusions in `config/spotbugs/exclude.xml` |
| PMD | 7.28.0 | Bug-finding categories: all of `errorprone` and `multithreading`, plus 13 defect-oriented `bestpractices` rules (unused code, lost stack traces, reassigned parameters, non-exhaustive switches, and similar) | `config/pmd/bug-rules.xml` |
| AI-assisted code review | Claude Code (Claude Opus 5.5) | Prompt: read every class in `src/main` without running it, and report real defects (crashes, wrong status codes, state-machine holes, dead code, proposal requirements not implemented), not style | n/a |

Checkstyle (Google Java Style) checks style separately; see the README.

## Why a second tool and a stricter rule set

SpotBugs found **no bugs** in the first-iteration code, both at its default confidence threshold
and when the threshold was lowered to `low` (its most stringent setting). Following the
assignment's advice, we added PMD with its bug-finding rule categories, and an AI review to find
logic bugs that rule-based tools cannot see.

### Disabled PMD checks (with reasons)

These are listed in `config/pmd/bug-rules.xml`:

| Rule | Reason |
| --- | --- |
| `AvoidFieldNameMatchingMethodName` | Spring and JPA require field names that match getters; not a bug. |
| `AvoidDuplicateLiterals` | Repeated JSON keys and error codes are clearer inline; style, not a bug. |
| `AvoidLiteralsInIfCondition` | Flags any literal such as `0` in a condition; style preference. |
| `AvoidUsingVolatile`, `UseConcurrentHashMap`, `DoNotUseThreads` | Flag patterns Spring uses on purpose for container-managed singletons; the service starts no threads of its own. |
| `pmdTest` task | Static-analysis requirements apply to the service; test code is covered by SpotBugs. |

## Before and after reports

| | Before (commit `9ce8628`, first iteration, `main`) | After (this branch) |
| --- | --- | --- |
| PMD | [3 violations](../reports/static-analysis/before/pmd-main.html) ([xml](../reports/static-analysis/before/pmd-main.xml)) | [0 violations](../reports/static-analysis/after/pmd-main.html) ([xml](../reports/static-analysis/after/pmd-main.xml)) |
| SpotBugs | [0 bugs](../reports/static-analysis/before/spotbugs-main.html) | [0 bugs](../reports/static-analysis/after/spotbugs-main.html) (after fixing 1 in new code, below) |
| AI review | 5 defects (below) | all fixed |

The latest reports for the current code are also copied to `reports/pmd/` and `reports/spotbugs/`
by `scripts/run-all-tests.sh`, and uploaded by every CI run.

## Findings and fixes

### PMD (before report)

| # | File:line | Rule | Fix |
| --- | --- | --- | --- |
| P1 | `service/InsufficientAvailabilityException.java:4` | `MissingSerialVersionUID` | Added `serialVersionUID`. Without it, serialized exceptions can fail to deserialize after an unrelated class change. |
| P2 | `service/ReservationCancellationException.java:4` | `MissingSerialVersionUID` | Same fix. |
| P3 | `service/ReservationConfirmationException.java:4` | `MissingSerialVersionUID` | Same fix. |

### AI-assisted review (before)

| # | Location (before) | Defect | Fix | Regression test |
| --- | --- | --- | --- | --- |
| R1 | `ReservationService.cancelReservation`, `default ->` branch of the status switch | Cancelling an `EXPIRED` or already `CANCELLED` reservation threw `IllegalStateException`, which the API returned as **HTTP 500**. The proposal requires an error such as `RESERVATION_EXPIRED`. | New `CancellationError` values `RESERVATION_EXPIRED` and `RESERVATION_ALREADY_CANCELLED`, both mapped to **409**. | `ReservationCancelServiceTest.cancelExpiredReservationIsRejected`, `cancelAlreadyCancelledReservationIsRejected`; `ApiPartitionsTest$CancelReservation.cancelOnceThenRejectRepeat` |
| R2 | `ReservationService.reserveTickets` | Tickets could be reserved for an event that had **already started or finished** (only search filtered past events). | Rejected with **409 `EVENT_ALREADY_STARTED`**. | `ReservationServiceTest.reserveTicketsRejectsEventThatAlreadyStarted`; `ApiPartitionsTest$ReserveTickets.startedEventIsNotOnSale` |
| R3 | Whole service | The proposal's "background process releases expired holds" did not exist. An unconfirmed, uncancelled hold kept its tickets off sale forever (expiry only happened if someone tried to confirm). | `HoldExpiryService` + `HoldExpiryScheduler` (every 30 s, row-locked). | `HoldExpiryServiceTest`, `HoldExpiryIntegrationTest`, `HoldExpirySchedulerIntegrationTest`, `PostgresIntegrationTest.holdExpiryReleasesOverdueHoldOnPostgres` |
| R4 | `ReservationExceptionHandler.handleInvalidRequest` | Dead code: `ReservationController` has its own `IllegalArgumentException` handler, which always takes precedence, so this handler (and its documented `INVALID_REQUEST` body) could never run. | Removed; documented in the class Javadoc. | n/a (no behaviour change) |
| R5 | `src/main/resources/db/seed.sql` | Event dates were fixed (Nov 2026 to Mar 2027). Two seeded events were already in the past, so they disappeared from search and, after R2, could not be reserved. The Postman collection used one of them. | Start times are now relative to `now()` and refreshed on every seed run. | `PostgresIntegrationTest.seedFileLoadsWithRelativeEventTimes` |

### Found in new second-iteration code before it was merged

| Tool | Finding | Fix |
| --- | --- | --- |
| SpotBugs `CT_CONSTRUCTOR_THROW` | `AdmissionPolicy` constructor throws on invalid durations, leaving a partly built object open to finalizer attacks. | Class made `final`. |
| PMD `PreserveStackTrace` | `TicketValidationService` wrapped a `DataIntegrityViolationException` in `ScanConflictException` without its cause. | Added a constructor that keeps the cause. |
| SpotBugs `EI_EXPOSE_REP` (tests) | Test double `InMemoryValidationStores.scans()` returned its internal map. | Returns an unmodifiable view. |
| SpotBugs `EI_EXPOSE_REP2` | `SeedDataRefresher` stores the injected `DataSource`. False positive: the connection pool is a shared Spring bean by design and cannot be copied. | Narrow exclusion for this class and pattern only, with the reason, in `config/spotbugs/exclude.xml`. |

## How to rerun

```sh
./gradlew pmdMain spotbugsMain          # fails on any finding
open build/reports/pmd/main.html build/reports/spotbugs/main.html
```

To reproduce the "before" report, check out commit `9ce8628` and copy `config/pmd/bug-rules.xml`
and the `pmd { ... }` block from `build.gradle` onto it, then run `./gradlew pmdMain`.
