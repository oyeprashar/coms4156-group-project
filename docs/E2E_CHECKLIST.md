# End-to-end client/service test checklist

<!-- AI Generated (Claude Code, Claude Opus 5.5), reviewed and edited by Aditya Unnikrishnan. -->

These tests exercise the service through the two client programs in [`clients/`](../clients/),
the same way the clients use it. They are **automated** in `clients/e2e/src/test/java/edu/columbia/coms4156/clients/e2e/`:
`ClientServiceE2eTest` (E2E-01 to E2E-12, one test per row below, in the same order) and
`MultiProcessClientE2eTest` (E2E-13 to E2E-15). The checklist below gives the exact commands
and expected outcomes, so the same tests can also be run by hand, for example during a demo.

The suite runs against two targets:

| Target | URL | When it runs |
| --- | --- | --- |
| **Deployed service (Cloud Run + Cloud SQL)** | `https://ticketing-30511452582.us-east1.run.app` | `bash scripts/run-e2e.sh --cloud`; CI workflow `cloud-e2e.yml` on every push to `main`, daily, and on demand |
| Local copy (service jar + PostgreSQL in Docker) | `http://localhost:8080` | `bash scripts/run-e2e.sh`; CI job `e2e` on every push |

## Running the automated suite

```sh
# The deployed cloud service: client E2E suite + Postman collection (Newman).
# Reports: reports/e2e-cloud/.
bash scripts/run-e2e.sh --cloud
# or only the client E2E suite:
./gradlew -p clients :e2e:cloudTest

# Local: starts PostgreSQL (Docker) and the service with seed data, runs the same tests,
# and saves the reports to reports/e2e/.
bash scripts/run-e2e.sh

# Any other running service:
bash scripts/run-e2e.sh --base-url https://OTHER-SERVICE-URL
./gradlew -p clients :e2e:test -Pe2e.baseUrl=https://OTHER-SERVICE-URL
```

`./gradlew -p clients build` does **not** run the E2E tests (they are skipped without a URL), so
an ordinary build never writes to the cloud database.

The service must load `db/seed.sql` (`SEED_DATABASE=always`, set by the cloud deployment and
the local script). It re-runs the seed every hour, which keeps `evt_gate_demo` two hours or less
away and restocks it, so the tests work against an instance that has been running for days.
Before the first test, the suite waits up to 90 seconds for `evt_gate_demo` to be listed (an
idle Cloud Run instance may run an overdue refresh only once requests arrive) and otherwise
fails with a message explaining that the deployment's seed data is out of date. Each run uses
new customer, scanner, and instance IDs, so it can be repeated against the same database.

## Manual checklist

Setup, once per terminal (macOS/Linux; on Windows use `gradlew.bat` and Git Bash):

```sh
./gradlew -p clients installDist
# The clients call the deployed service by default. For a local service instead:
# export TICKETING_BASE_URL=http://localhost:8080
SF=clients/storefront/build/install/storefront/bin/storefront
GS=clients/gate-scanner/build/install/gate-scanner/bin/gate-scanner
```

Use a new suffix in IDs (for example your initials plus a number) each time you repeat the
list. `evt_gate_demo` always starts within the next two hours, because the service re-runs the
seed every hour.

| ID | Steps (inputs) | Expected outcome | Pass? |
| --- | --- | --- | --- |
| E2E-01 | `$SF search` then `$SF search --city Chicago --category sports` | First list includes `evt_gate_demo` and `evt_001`. Second list includes `evt_005` and not `evt_001`. Exit code 0. | ☐ |
| E2E-02 | `$SF search --keyword "Doors Open"` (note LEFT = *N*), then `$SF buy --event evt_gate_demo --qty 2 --customer cust-me-1 --card 4242424242424242`, then search again | `ORDER … CONFIRMED`, two `TICKET tkt_…` lines, `total 84.00`. LEFT is now *N*−2. | ☐ |
| E2E-03 | `$SF buy --event evt_gate_demo --qty 3 --customer cust-me-2 --card 4000000000000002`, then search | `ORDER … PAYMENT_DECLINED`, `note: CARD_DECLINED; hold released`, exit code 1. LEFT unchanged. | ☐ |
| E2E-04 | `$SF hold --event evt_001 --qty 2 --customer cust-me-3` (note the order ID), then `$SF --data-dir /tmp/sf-b --instance storefront-b orders` (another instance has no such order), then `$SF cancel --order <order ID>` | Hold shows `HELD` and an expiry. The second instance lists nothing. Cancel shows `CANCELLED`. (The automated test also checks that a different customer gets `RESERVATION_NOT_OWNED`.) | ☐ |
| E2E-05 | `$SF best --city Brooklyn --category comedy --qty 1 --budget 40 --customer cust-me-4 --card 4242424242424242` | Buys `evt_007` (cheapest: 25.00 + 1.50 minimum fee), `total 26.50`, `CONFIRMED`. | ☐ |
| E2E-06 | Using both tickets from E2E-02: `printf "T1\nT2\n" \| $GS --event evt_gate_demo --gate gate-msg-north --scanner-id north-me`, then `echo T1 \| $GS --event evt_gate_demo --gate gate-msg-south --scanner-id south-me` | First run: two `[GREEN ] OPEN  Welcome!` lines. Second: `[RED   ] DENY  T1 already used at gate-msg-north at …`. | ☐ |
| E2E-07 | Buy 1 ticket (as in E2E-02). In two terminals, start `$GS --event evt_gate_demo --gate gate-msg-north --scanner-id race-a` and the same with `race-b`, then paste the ticket ID into both at the same time | Exactly one terminal shows `[GREEN ] OPEN`; the other shows `already used`. | ☐ |
| E2E-08 | Buy 1 ticket T. `echo tkt_nope \| $GS --event evt_gate_demo --gate gate-msg-north`; `echo T \| $GS --event evt_gate_demo --gate gate-uc-east`; `echo T \| $GS --event evt_001 --gate gate-msg-north`; then `echo T \| $GS --event evt_gate_demo --gate gate-msg-north` | `is not a valid ticket`; `cannot enter at this gate's venue`; `is for a different event`; then `[GREEN ] OPEN` (rejections did not use the ticket). | ☐ |
| E2E-09 | Buy 1 ticket T. `echo T \| $GS --event evt_gate_demo --mode VERIFY --scanner-id desk-me`, then `echo T \| $GS --event evt_gate_demo --gate gate-msg-north` | `[GREEN ] VALID  T is valid (not used)`, then `[GREEN ] OPEN`. | ☐ |
| E2E-10 | Buy 2 tickets. `printf "T1\nT2\ntkt_fake\n" \| $GS --event evt_gate_demo --gate gate-msg-north --scanner-id audit-me`, then `$GS --event evt_gate_demo --scanner-id audit-me report` | Report rows `ADMIT 2 2` and `NOT_FOUND 1 1` (local vs. service), then `RECONCILED`, exit code 0. | ☐ |
| E2E-11 | Buy 2 tickets (note the order ID). `$SF export --order <order ID> --file /tmp/tickets.txt`, then `$GS --event evt_gate_demo --gate gate-msg-north --input /tmp/tickets.txt` | `Wrote 2 ticket ID(s)`; two `[GREEN ] OPEN` lines. | ☐ |
| E2E-12 | `echo tkt_any \| $GS --base-url http://127.0.0.1:9 --attempts 1 --event evt_gate_demo` | `[AMBER ] STAFF  tkt_any: service unreachable, check ticket by hand (queued)`; exit code 1. | ☐ |
| E2E-13 | **Separate client processes.** In two terminals at once: `$SF --data-dir /tmp/box buy --event evt_gate_demo --qty 2 --customer cust-box-1 --card 4242424242424242` and the same with `--data-dir /tmp/kiosk --customer cust-kiosk-1`. Put all 4 ticket IDs in a file, in a different order per copy. In three terminals at once: `$GS --data-dir /tmp/gN --scanner-id gN-me --event evt_gate_demo --gate gate-msg-north --input ticketsN.txt` (N = 1, 2, 3; use `gate-msg-south` for one of them). Then `$GS --data-dir /tmp/gN --scanner-id gN-me --event evt_gate_demo report` for each | Both purchases confirmed. Across the three scanners, exactly 4 `[GREEN ] OPEN` lines and 8 `already used` lines in total. Every report ends with `RECONCILED`. | ☐ |
| E2E-14 | `curl -si -H "X-Client-Id: probe-me" "$TICKETING_BASE_URL/v1/events?pageSize=1"`, then the same with `-H "X-Client-Id: not a valid id"` | HTTP 200 with JSON and `X-Client-Id: probe-me` in the response, through Cloud Run's front end. The invalid ID comes back as `X-Client-Id: invalid`. | ☐ |
| E2E-15 | `$SF search --keyword "Doors Open"` | `evt_gate_demo` is listed and STARTS is in the future but less than 24 hours away (on sale, and inside the entry window), even when the instance has run for days. | ☐ |

## What each test covers in the service

| Service endpoint | Covered by |
| --- | --- |
| `GET /v1/events` | E2E-01, 02, 03, 05, 14, 15 |
| `POST /v1/reservations` | E2E-02 to 11, 13 |
| `POST /v1/reservations/{id}/confirm` | E2E-02, 05 to 11, 13 |
| `POST /v1/reservations/{id}/cancel` | E2E-03 (automatic release on decline), E2E-04 |
| `POST /v1/validate-ticket` | E2E-06 to 13 |
| `GET /v1/scanners/{id}/scans` | E2E-10, 13 |
| Multiple client instances | E2E-04 (two storefronts), E2E-06, 07, 10 (several scanner IDs), **E2E-13 (2 storefront and 3 scanner processes at once)**, E2E-14 (`X-Client-Id`) |
| Cloud deployment specifics | E2E-14 (custom header passes Cloud Run's front end), E2E-15 (scheduled seed refresh keeps demo data current) |

## Latest results

`scripts/run-e2e.sh --cloud` writes [reports/e2e-cloud/summary.txt](../reports/e2e-cloud/summary.txt)
(client E2E and Newman against the deployed service) and the JUnit reports in
[reports/e2e-cloud/](../reports/e2e-cloud/). The local run writes the same files to
[reports/e2e/](../reports/e2e/summary.txt). CI uploads the cloud results as the
`cloud-e2e-reports` artifact.
