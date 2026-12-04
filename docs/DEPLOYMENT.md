# Deploying the service to Google Cloud Platform

<!-- AI Generated (Claude Code, Claude Opus 5.5), reviewed and edited by Aditya Unnikrishnan. -->

The service runs on **Cloud Run** (a container built from the repository's `Dockerfile`) and
stores its data in **Cloud SQL for PostgreSQL 17**. No secrets are stored in the repository: the
database password is kept in **Secret Manager** and passed to the container as an environment
variable at runtime.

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
| `ENTRY_OPENS_BEFORE` / `ENTRY_CLOSES_AFTER` | `PT24H` / `PT12H` | defaults |
| `HOLD_SWEEP_INTERVAL` | `PT30S` | default |
| `SHOW_SQL` | `false` | `false` |

## One-time setup

Replace `PROJECT_ID` and choose a region (the examples use `us-east1`). Run these in Cloud Shell
or with the `gcloud` CLI.

```sh
gcloud config set project PROJECT_ID
gcloud services enable run.googleapis.com sqladmin.googleapis.com \
  secretmanager.googleapis.com artifactregistry.googleapis.com cloudbuild.googleapis.com

# 1. Database
gcloud sql instances create ticketing-db --database-version=POSTGRES_17 \
  --tier=db-f1-micro --region=us-east1
gcloud sql databases create ticketing --instance=ticketing-db
DB_PASS="$(openssl rand -base64 24)"
gcloud sql users create ticketing --instance=ticketing-db --password="$DB_PASS"

# 2. Store the password as a secret (never commit it)
printf '%s' "$DB_PASS" | gcloud secrets create ticketing-db-password --data-file=-
PROJECT_NUMBER="$(gcloud projects describe PROJECT_ID --format='value(projectNumber)')"
gcloud secrets add-iam-policy-binding ticketing-db-password \
  --member="serviceAccount:${PROJECT_NUMBER}-compute@developer.gserviceaccount.com" \
  --role=roles/secretmanager.secretAccessor
gcloud projects add-iam-policy-binding PROJECT_ID \
  --member="serviceAccount:${PROJECT_NUMBER}-compute@developer.gserviceaccount.com" \
  --role=roles/cloudsql.client
```

## Deploy (and redeploy after each change)

From the repository root:

```sh
gcloud run deploy ticketing \
  --source . \
  --region us-east1 \
  --allow-unauthenticated \
  --add-cloudsql-instances PROJECT_ID:us-east1:ticketing-db \
  --set-env-vars "SEED_DATABASE=always,DB_USER=ticketing,DB_URL=jdbc:postgresql:///ticketing?cloudSqlInstance=PROJECT_ID:us-east1:ticketing-db&socketFactory=com.google.cloud.sql.postgres.SocketFactory" \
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

`--min-instances 1` keeps one instance running, so the hold-expiry background job runs
continuously and the first demo request is not slowed by a cold start.

## Verify the deployment

```sh
URL=https://YOUR-SERVICE-URL
curl "$URL/v1/events?keyword=Doors"                 # evt_gate_demo is listed
bash scripts/run-e2e.sh --base-url "$URL"           # full client E2E suite (12 tests)
npx newman run postman/ticketing.postman_collection.json --env-var "baseUrl=$URL"
```

Clients on any machine connect with `--base-url "$URL"` or `export TICKETING_BASE_URL="$URL"`
(see [clients/README.md](../clients/README.md)).

## Giving the mentor access

- The API is public (`--allow-unauthenticated`), so the mentor can call it from Postman, curl, or
  the clients with just the URL.
- To let the mentor view logs and redeploy: `gcloud projects add-iam-policy-binding PROJECT_ID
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
