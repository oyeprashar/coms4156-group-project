# Ticketing service clients

<!-- AI Generated (Claude Code, Claude Opus 5.5), reviewed and edited by Aditya Unnikrishnan. -->

Two independent client programs that use the ticketing service's HTTP API to run part of their
own operation. They are the two clients described in Part 3 of our proposal. Neither is a front
end for the service: each has its own business logic and state, and calls the service only for
the inventory, reservation, and ticket-validation work it owns.

| | Storefront (Client 1) | Gate scanner (Client 2) |
| --- | --- | --- |
| Who runs it | A box office, reseller, or kiosk selling tickets | A device at a venue entrance |
| Its own logic | Prices orders and adds its booking fee, picks the cheapest event within a budget, takes payment with its own (simulated) card processor, releases the hold if payment fails, retries confirms safely, keeps a local order book | Controls a (simulated) turnstile, ignores barcode double reads, retries with the same scan ID, fails closed and queues scans when offline, keeps a local scan journal, reconciles it with the service at shift end |
| Endpoints used | `GET /v1/events`, `POST /v1/reservations`, `POST /v1/reservations/{id}/confirm`, `POST /v1/reservations/{id}/cancel` | `POST /v1/validate-ticket`, `GET /v1/scanners/{scannerId}/scans` |
| Traffic | Read-heavy, bursty | Low-latency writes that must be safe to retry |
| Local state | `~/.ticketing-storefront/` (instance ID, `orders.json`) | `~/.ticketing-gate-scanner/` (scanner ID, `journal-<event>.csv`) |

**Independence from the service.** The clients are a separate Gradle build
(`clients/settings.gradle`) that shares no code with the service. They depend only on the
documented JSON fields and ignore any others. Unknown result codes are treated as rejections.
They would work unchanged with any server that implements the same endpoints. The proposal's
optional "Client 3" (payment orchestration) is folded into the storefront's checkout.

## Build

Requires JDK 17 or newer. Use the service's Gradle wrapper from the repository root:

```sh
./gradlew -p clients build          # compiles both clients and runs their unit tests
./gradlew -p clients installDist    # creates runnable scripts
```

The runnable scripts are created at:

- `clients/storefront/build/install/storefront/bin/storefront`
- `clients/gate-scanner/build/install/gate-scanner/bin/gate-scanner`

(each has a `.bat` twin for Windows). You can also run without installing, for example
`./gradlew -p clients :storefront:run --args="search"`.

## Connect to the service

By default both clients call the **deployed service on Google Cloud Run**:
`https://ticketing-30511452582.us-east1.run.app`. Nothing needs to be set up to use it.

To use another service, pass `--base-url URL` to any command, or set the `TICKETING_BASE_URL`
environment variable. The order is: `--base-url`, then `TICKETING_BASE_URL`, then the cloud URL.

```sh
# A service running on this machine (see the main README: docker compose + ./gradlew bootRun)
export TICKETING_BASE_URL=http://localhost:8080
# Back to the cloud service
unset TICKETING_BASE_URL
```

Each run prints the URL it uses (the gate scanner's first line ends with `-> URL`).

## Storefront usage

```sh
SF=clients/storefront/build/install/storefront/bin/storefront
$SF search --city "New York" --category concert
$SF buy --event evt_gate_demo --qty 2 --customer cust_alice --card 4242424242424242
$SF best --city Brooklyn --category comedy --qty 2 --budget 80 --customer cust_bob \
    --card 4242424242424242
$SF hold --event evt_001 --qty 2 --customer cust_carol
$SF checkout --order ord_1a2b3c4d --card 4242424242424242
$SF cancel --order ord_1a2b3c4d
$SF orders
$SF export --order ord_1a2b3c4d --file tickets.txt    # ticket IDs for the gate scanner
```

| Option | Meaning |
| --- | --- |
| `--instance ID` | Instance ID sent as `X-Client-Id` (default: generated once and saved) |
| `--data-dir DIR` | Where the instance ID and order book are kept (default `~/.ticketing-storefront`) |

Simulated cards: any 12 to 19 digit number that passes the Luhn check is approved, for example
`4242424242424242`. `4000000000000002` is always declined, and charges over 2000.00 are declined.
Prices are the event's minimum price plus a 5% booking fee (at least 1.50).

Exit codes: 0 success, 1 service error or declined payment, 2 usage error.

## Gate scanner usage

```sh
GS=clients/gate-scanner/build/install/gate-scanner/bin/gate-scanner
# Interactive: type or scan ticket IDs, one per line; "quit" to stop.
$GS --event evt_gate_demo --gate gate-msg-north --scanner-id msg-north-1
# From a file of ticket IDs (for example, from "storefront export"):
$GS --event evt_gate_demo --gate gate-msg-north --input tickets.txt
# Help-desk check that does not use the ticket:
$GS --event evt_gate_demo --mode VERIFY
# After an outage: send queued scans, then compare the journal with the service:
$GS --event evt_gate_demo --scanner-id msg-north-1 flush
$GS --event evt_gate_demo --scanner-id msg-north-1 report
```

| Option | Meaning |
| --- | --- |
| `--event ID` (required) | Event this entrance admits |
| `--gate ID` | Gate the scanner stands at (seeded gates: `gate-msg-north`, `gate-msg-south`, `gate-barclays-main`, `gate-uc-east`, `gate-uc-west`) |
| `--scanner-id ID` | This scanner's ID (default: generated once and saved) |
| `--mode REDEEM\|VERIFY` | `REDEEM` (default) admits and uses tickets; `VERIFY` only checks them |
| `--input FILE` | Read ticket IDs from a file instead of standard input |
| `--attempts N` | Tries per request before failing closed (default 3) |
| `--data-dir DIR` | Where the scanner ID and journals are kept |

Output is one line per scan:

```
[GREEN ] OPEN  Welcome! tkt_6f1c...
[RED   ] DENY  tkt_6f1c... already used at gate-msg-north at 2026-12-01T19:02:11.123Z
[AMBER ] STAFF tkt_9a... : service unreachable, check ticket by hand (queued)
```

## Running many instances at once

Any number of storefronts and scanners can run at the same time on different machines. The
service keeps them apart as follows:

| Mechanism | What the service does with it |
| --- | --- |
| `X-Client-Id` header (every request, both clients) | Each instance has a stable ID (`storefront-xxxxxxxx`, `scanner-xxxxxxxx`, or the one you pass). The service echoes it in the response and writes it into every log line (`client=...`), so each request can be traced to the instance that sent it. |
| `customerId` (storefront) | Reservations are owned by a customer. Confirm and cancel are rejected with 403 `RESERVATION_NOT_OWNED` for any other customer, so one storefront cannot change another's orders. |
| `scannerId` (gate scanner) | Stored with every scan and with each ticket's redemption. `GET /v1/scanners/{scannerId}/scans` returns one scanner's own scans and totals. |
| `scanId` (gate scanner) | Unique per scan. A retry with the same ID returns the stored result, while a reused ID for a different scan is rejected. Two scanners can never be confused even if their requests interleave. |
| Database row locks | When several scanners redeem one ticket at the same moment, exactly one is admitted (see E2E-07). |

To try it on one machine, give each instance its own `--data-dir` (or `--instance` /
`--scanner-id`) and run them in separate terminals. On team laptops the generated IDs are
already different.

## Tests

- Unit tests: `./gradlew -p clients :storefront:test :gate-scanner:test`. They run against a
  stub HTTP server, so no service is needed. `BaseUrlTest` checks which URL each client calls.
- End-to-end tests against the deployed service: `./gradlew -p clients :e2e:cloudTest`, or
  `bash scripts/run-e2e.sh --cloud` (also runs the Postman collection). They include E2E-13,
  which starts two storefronts and three gate scanners as separate processes at the same time.
- The same tests against a local service: `bash scripts/run-e2e.sh`. See
  [docs/E2E_CHECKLIST.md](../docs/E2E_CHECKLIST.md).
- `./gradlew -p clients build` skips the E2E tests, so it never writes to the cloud database.
