#!/usr/bin/env bash
#
# AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan.
#
# Runs the end-to-end tests (docs/E2E_CHECKLIST.md, E2E-01 to E2E-15) and the Postman
# collection (with Newman, when npx is installed) against one service.
#
# Usage:
#   bash scripts/run-e2e.sh --cloud               # the deployed Cloud Run service
#   bash scripts/run-e2e.sh                       # local: PostgreSQL in Docker + service jar
#   bash scripts/run-e2e.sh --base-url URL        # any other running service
#
# Local mode needs Docker. It starts PostgreSQL with Docker Compose, builds and starts the
# service with SEED_DATABASE=always (which loads db/seed.sql), runs the tests, and stops what it
# started. Reports go to reports/e2e-cloud/ (--cloud) or reports/e2e/ (otherwise).

set -uo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR" || exit 1
PORT="${E2E_PORT:-8080}"
CLOUD_URL="https://ticketing-30511452582.us-east1.run.app"
BASE_URL=""
REPORT_DIR="reports/e2e"
APP_LOG="$ROOT_DIR/build/e2e-service.log"
app_pid=""
started_postgres=false

while [[ $# -gt 0 ]]; do
  case "$1" in
    --cloud) BASE_URL="$CLOUD_URL"; REPORT_DIR="reports/e2e-cloud"; shift ;;
    --base-url) BASE_URL="$2"; shift 2 ;;
    -h|--help) sed -n '3,16p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) echo "Unknown option: $1" >&2; exit 2 ;;
  esac
done

cleanup() {
  if [[ -n "$app_pid" ]] && kill -0 "$app_pid" 2>/dev/null; then
    kill "$app_pid" 2>/dev/null
    wait "$app_pid" 2>/dev/null
  fi
  if [[ "$started_postgres" == true ]]; then
    docker compose stop postgres >/dev/null 2>&1
  fi
}
trap cleanup EXIT

if [[ -z "$BASE_URL" ]]; then
  BASE_URL="http://localhost:$PORT"
  if curl -s -o /dev/null "$BASE_URL/v1/events"; then
    echo "Port $PORT is already in use; stop that server or use --base-url." >&2
    exit 1
  fi
  if [[ -z "$(docker compose ps --status running -q postgres 2>/dev/null)" ]]; then
    started_postgres=true
  fi
  docker compose up -d --wait postgres || { echo "PostgreSQL did not start." >&2; exit 1; }

  ./gradlew --console=plain bootJar || exit 1
  jar="$(find build/libs -name '*.jar' ! -name '*-plain.jar' | head -n 1)"
  mkdir -p build
  echo "Starting the service on port $PORT (log: build/e2e-service.log)..."
  PORT="$PORT" SEED_DATABASE=always java -jar "$jar" >"$APP_LOG" 2>&1 &
  app_pid=$!
  for _ in $(seq 1 90); do
    curl -s -o /dev/null "$BASE_URL/v1/events" && break
    kill -0 "$app_pid" 2>/dev/null || { echo "Service exited; see $APP_LOG" >&2; exit 1; }
    sleep 1
  done
fi

mkdir -p "$REPORT_DIR"
rm -rf "$REPORT_DIR/html" "$REPORT_DIR"/*.xml

echo "Running client E2E tests against $BASE_URL"
./gradlew --console=plain -p clients :e2e:test "-Pe2e.baseUrl=$BASE_URL"
client_status=$?
cp -R clients/e2e/build/reports/tests/test "$REPORT_DIR/html" 2>/dev/null
cp clients/e2e/build/test-results/test/*.xml "$REPORT_DIR/" 2>/dev/null

if command -v npx >/dev/null 2>&1; then
  echo "Running the Postman collection (Newman) against $BASE_URL"
  npx --yes newman@6 run postman/ticketing.postman_collection.json \
    --env-var "baseUrl=$BASE_URL" \
    --reporters cli,junit --reporter-junit-export "$REPORT_DIR/newman-results.xml"
  newman_status=$?
  newman_result="$([[ $newman_status -eq 0 ]] && echo PASSED || echo FAILED)"
else
  newman_status=0
  newman_result="SKIPPED (npx not installed)"
fi

status=$(( client_status != 0 || newman_status != 0 ))
{
  echo "E2E run: $(date -u +%Y-%m-%dT%H:%M:%SZ) against $BASE_URL, commit $(git rev-parse --short HEAD)"
  echo "Client E2E tests: $([[ $client_status -eq 0 ]] && echo PASSED || echo FAILED)"
  echo "Postman collection (Newman): $newman_result"
  echo "Result: $([[ $status -eq 0 ]] && echo PASSED || echo FAILED)"
} | tee "$REPORT_DIR/summary.txt"
exit $status
