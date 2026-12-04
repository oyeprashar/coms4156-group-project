# End-to-end client/service test checklist

<!-- AI Generated (Claude Code, Claude Opus 5.5), reviewed and edited by Aditya Unnikrishnan. -->

These tests exercise the service through the two client programs in [`clients/`](../clients/),
the same way the clients use it. They are **automated** in
`clients/e2e/src/test/java/edu/columbia/coms4156/clients/e2e/ClientServiceE2eTest.java` (one
test per row below, in the same order) and run in CI (`e2e` job). The checklist below gives the
exact commands and expected outcomes, so the same tests can also be run by hand, for example
against the cloud deployment during a demo.

## Running the automated suite

```sh
# Local: starts PostgreSQL (Docker) and the service with seed data, runs the suite,
# and saves the reports to reports/e2e/.
bash scripts/run-e2e.sh

# Against any running service, for example the cloud deployment:
bash scripts/run-e2e.sh --base-url https://YOUR-SERVICE-URL
# or directly:
./gradlew -p clients :e2e:test -Pe2e.baseUrl=https://YOUR-SERVICE-URL
```

The service must have loaded `db/seed.sql` (the cloud and local scripts set
`SEED_DATABASE=always`). Each run uses new customer and scanner IDs, so it can be repeated
against the same database.

## Manual checklist

Setup, once per terminal (macOS/Linux; on Windows use `gradlew.bat` and Git Bash):

```sh
./gradlew -p clients installDist
export TICKETING_BASE_URL=http://localhost:8080     # or the cloud URL
SF=clients/storefront/build/install/storefront/bin/storefront
GS=clients/gate-scanner/build/install/gate-scanner/bin/gate-scanner
```

Use a new suffix in IDs (for example your initials plus a number) each time you repeat the
list. `evt_gate_demo` starts two hours after the seed was loaded; if the service has been
running for more than about 36 hours, restart it (which re-seeds) before running steps 6 to 11.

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

## What each test covers in the service

| Service endpoint | Covered by |
| --- | --- |
| `GET /v1/events` | E2E-01, 02, 03, 05 |
| `POST /v1/reservations` | E2E-02 to 11 |
| `POST /v1/reservations/{id}/confirm` | E2E-02, 05 to 11 |
| `POST /v1/reservations/{id}/cancel` | E2E-03 (automatic release on decline), E2E-04 |
| `POST /v1/validate-ticket` | E2E-06 to 12 |
| `GET /v1/scanners/{id}/scans` | E2E-10 |
| Multiple client instances | E2E-04 (two storefronts), E2E-06, 07, 10 (several scanner IDs) |

## Latest results

`scripts/run-e2e.sh` writes [reports/e2e/summary.txt](../reports/e2e/summary.txt) and the JUnit
report in [reports/e2e/html/](../reports/e2e/html/index.html).
