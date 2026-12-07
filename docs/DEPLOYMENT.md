# Deploying the service to Google Cloud Platform

<!-- AI Generated (Claude Code, Claude Opus 5.5), reviewed and edited by Aditya Unnikrishnan. -->

The service runs on **Cloud Run** (a container built from the repository's `Dockerfile`) and
stores its data in **Cloud SQL for PostgreSQL 17**. No secrets are stored in the repository: the
database password is kept in **Secret Manager** and passed to the container as an environment
variable at runtime.

**Current deployment:** <https://ticketing-30511452582.us-east1.run.app> (project
`vernal-verve-511700-u0`, region `us-east1`, service `ticketing`, Cloud SQL instance
`ticketing-db`). Both client programs use this URL by default.

```
 storefront client(s) ─┐                           ┌──────────────────────────┐
                       ├─ HTTPS ─► Cloud Run ─────► │ Cloud SQL (PostgreSQL 17) │
 gate scanner(s) ──────┘           ticketing        └──────────────────────────┘
 (team laptops)                    (this repo)       DB_PASSWORD from Secret Manager
```

## Configuration (environment variables)

All settings are in `src/main/resources/application.properties` and read from environment
variables, with defaults that match the local Docker Compose database.

| Variable | Default | Cloud value |
| --- | --- | --- |
| `PORT` | `8080` | set by Cloud Run |
| `DB_URL` | `jdbc:postgresql://localhost:5433/ticketing` | Cloud SQL URL (below) |
| `DB_USER` | `ticketing` | `ticketing` |
| `DB_PASSWORD` | `ticketing` (local only) | from Secret Manager |
| `SEED_DATABASE` | `never` | `always` (loads `db/seed.sql` on each start; idempotent) |
| `SEED_REFRESH_INTERVAL` | `PT1H` | default (when the seed is loaded, it is also re-run on this interval) |
| `ENTRY_OPENS_BEFORE` / `ENTRY_CLOSES_AFTER` | `PT24H` / `PT12H` | defaults |
| `HOLD_SWEEP_INTERVAL` | `PT30S` | default |
| `SHOW_SQL` | `false` | `false` |

## One-time setup

Set these three variables first, in the same shell you run every later command in. All
commands below use them, so the project ID is typed only once. (A placeholder left unreplaced
inside `DB_URL` is easy to miss; see [Troubleshooting](#troubleshooting).)

```sh
PROJECT_ID=your-project-id          # e.g. vernal-verve-511700-u0
REGION=us-east1
INSTANCE="$PROJECT_ID:$REGION:ticketing-db"   # Cloud SQL connection name

gcloud config set project "$PROJECT_ID"
gcloud services enable run.googleapis.com sqladmin.googleapis.com \
  secretmanager.googleapis.com artifactregistry.googleapis.com cloudbuild.googleapis.com

# 1. Database
gcloud sql instances create ticketing-db --database-version=POSTGRES_17 \
  --tier=db-f1-micro --region="$REGION"
gcloud sql databases create ticketing --instance=ticketing-db
DB_PASS="$(openssl rand -base64 24)"
gcloud sql users create ticketing --instance=ticketing-db --password="$DB_PASS"

# 2. Store the password as a secret (never commit it)
printf '%s' "$DB_PASS" | gcloud secrets create ticketing-db-password --data-file=-
PROJECT_NUMBER="$(gcloud projects describe "$PROJECT_ID" --format='value(projectNumber)')"
gcloud secrets add-iam-policy-binding ticketing-db-password \
  --member="serviceAccount:${PROJECT_NUMBER}-compute@developer.gserviceaccount.com" \
  --role=roles/secretmanager.secretAccessor
gcloud projects add-iam-policy-binding "$PROJECT_ID" \
  --member="serviceAccount:${PROJECT_NUMBER}-compute@developer.gserviceaccount.com" \
  --role=roles/cloudsql.client
```

## Deploy (and redeploy after each change)

From the repository root, with `PROJECT_ID`, `REGION`, and `INSTANCE` set as above:

```sh
gcloud run deploy ticketing \
  --source . \
  --region "$REGION" \
  --allow-unauthenticated \
  --add-cloudsql-instances "$INSTANCE" \
  --set-env-vars "SEED_DATABASE=always,DB_USER=ticketing,DB_URL=jdbc:postgresql:///ticketing?cloudSqlInstance=$INSTANCE&socketFactory=com.google.cloud.sql.postgres.SocketFactory" \
  --set-secrets "DB_PASSWORD=ticketing-db-password:latest" \
  --min-instances 1
```

`--source .` builds the `Dockerfile` with Cloud Build. The command prints the service URL, for
example `https://ticketing-abc123-ue.a.run.app`.

> **Connecting to Cloud SQL.** The `DB_URL` above uses the Cloud SQL socket factory
> (`com.google.cloud.sql:postgres-socket-factory`, a runtime dependency in `build.gradle`), so
> the instance needs no public IP. Alternatively, enable a public IP, add an authorized
> network, and set `DB_URL=jdbc:postgresql://PUBLIC_IP:5432/ticketing`. Either way, no password
> goes into the repository.

`--min-instances 1` keeps one instance running, so the first demo request is not slowed by a
cold start.

**Background jobs on Cloud Run.** Two jobs run inside the service: hold expiry (every 30 seconds)
and the seed refresh (every hour, `SeedDataRefresher`). The seed refresh matters for a
long-running instance: Spring loads `db/seed.sql` only at startup, and `evt_gate_demo` starts two
hours after the seed runs, so without the refresh the demo event would start, leave its entry
window, and could no longer be bought or scanned. By default Cloud Run gives an instance CPU only
while it handles requests, so a job that falls due while the instance is idle runs as soon as the
next requests arrive. That is enough here: the E2E suite waits up to 90 seconds for the demo
event before its first test. To run the jobs exactly on time, deploy with `--no-cpu-throttling`
(this costs more, because the instance is billed while idle).

## Troubleshooting

"The user-provided container failed to start and listen on the port defined provided by the
PORT=8080 environment variable" almost always means the application exited while connecting to
the database: Spring stops before it opens the port when the database is unreachable. (The image
starts in about 6 seconds and uses about 290 MiB under Cloud Run's default 1 vCPU / 512 MiB, so
the timeout and memory are not the cause.) Find the real error with:

```sh
gcloud logging read 'resource.type="cloud_run_revision" AND resource.labels.service_name="ticketing"' \
  --limit 200 --format='value(textPayload)' | grep -E "Caused by|FATAL"
```

| `Caused by` line | Fix |
| --- | --- |
| `[PROJECT_ID:us-east1:ticketing-db] The Google Cloud SQL Admin API failed for the project "PROJECT_ID". Reason: 400 Bad Request` | A placeholder was left in `DB_URL`. Fix it without rebuilding: `gcloud run services update ticketing --region "$REGION" --update-env-vars "DB_URL=jdbc:postgresql:///ticketing?cloudSqlInstance=$INSTANCE&socketFactory=com.google.cloud.sql.postgres.SocketFactory"` |
| `403` / `NOT_AUTHORIZED` | The runtime service account lacks `roles/cloudsql.client`, or the Cloud SQL Admin API is not enabled (one-time setup, step 2). |
| `password authentication failed for user "ticketing"` | The secret and the database password differ. Set a new one with `gcloud sql users set-password ticketing --instance=ticketing-db --password=NEW`, then `printf NEW \| gcloud secrets versions add ticketing-db-password --data-file=-`, and redeploy. |
| `instance does not exist` | `INSTANCE` does not match `gcloud sql instances describe ticketing-db --format='value(connectionName)'`. |

Check the configured value with
`gcloud run services describe ticketing --region "$REGION" --format='yaml(spec.template.spec.containers[0].env)'`.

## Verify the deployment

```sh
URL=https://ticketing-30511452582.us-east1.run.app
curl "$URL/v1/events?keyword=Doors"      # evt_gate_demo is listed
bash scripts/run-e2e.sh --cloud          # client E2E suite (15 tests) + Postman collection
```

`run-e2e.sh --cloud` writes `reports/e2e-cloud/`. The `cloud-e2e.yml` GitHub Actions workflow
runs the same tests on every push to `main`, daily, and on demand. If the deployment moves to a
new URL, update `DEFAULT_BASE_URL` in `StorefrontApp` and `GateScannerApp`, `cloudUrl` in
`clients/e2e/build.gradle`, `CLOUD_URL` in `scripts/run-e2e.sh`,
`postman/cloud.postman_environment.json`, and the default in `cloud-e2e.yml` (or set the
`TICKETING_CLOUD_URL` repository variable).

The clients call this URL by default, from any machine. To point them somewhere else, use
`--base-url URL` or `export TICKETING_BASE_URL=URL` (see
[clients/README.md](../clients/README.md)).

## Giving the mentor access

- The API is public (`--allow-unauthenticated`), so the mentor can call it from Postman, curl, or
  the clients with just the URL.
- To let the mentor view logs and redeploy: `gcloud projects add-iam-policy-binding "$PROJECT_ID"
  --member=user:MENTOR_EMAIL --role=roles/run.developer` (and `roles/logging.viewer`).
- Logs: Cloud Run > ticketing > Logs. Every request line includes `client=<X-Client-Id>`, so
  requests from each client instance can be told apart.

## Local equivalent

```sh
docker compose up -d postgres
docker build -t ticketing .
docker run -p 8080:8080 -e SEED_DATABASE=always \
  -e DB_URL=jdbc:postgresql://host.docker.internal:5433/ticketing ticketing
```
