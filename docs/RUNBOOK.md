# CareLink operations runbook

Use the repository root. The new Compose project uses PostgreSQL 16 and fresh named volumes. The legacy PostgreSQL 18 project and its volume are still available through the existing local launchers. Do not mount a PostgreSQL 18 data directory into PostgreSQL 16.

## Start, check and stop

| Task | Command |
| --- | --- |
| Windows fresh Compose stack | `./deploy/scripts/start-stack.ps1` |
| Linux/macOS fresh Compose stack | `make up` |
| Isolated E2E stack (Windows) | `./deploy/scripts/start-stack.ps1 -E2E` |
| Isolated E2E stack (Linux/macOS) | `bash deploy/scripts/start-stack.sh --e2e` |
| Build combined image | `docker build -f deploy/Dockerfile -t carelink:phase7 .` |
| Stop fresh stack | `./deploy/scripts/stop-stack.ps1` or `make down` |
| Stop isolated E2E stack | `./deploy/scripts/stop-stack.ps1 -E2E` or `bash deploy/scripts/stop-stack.sh --e2e` |
| Legacy Windows PostgreSQL 18 app | `./deploy/scripts/start-docker-app.ps1` |

The launcher generates independent local keys and development account passwords in gitignored `deploy/.env.compose.local` (or `.env.compose.e2e`). Retain the file with the associated volume. It does not overwrite existing keys. The standard local URL is `http://127.0.0.1:10000`; Mailpit is at `http://127.0.0.1:8025`. The E2E stack uses ports 10001 and 8026. Mailpit intercepts mail locally, so no Gmail credentials are needed. The Docker image runs as UID 10001 with a 75% JVM MaxRAM allowance; the Compose app memory limit is 1 GiB.

Inspect the local stack with `docker compose --env-file deploy/.env.compose.local -f deploy/compose.yml ps` and append `logs --tail 100 app` for sanitized application logs. The Compose app healthcheck calls readiness. A stopped container preserves its named volumes; avoid `down -v` when retaining data.

## Checks and monitoring

- `/actuator/health/liveness` checks the application lifecycle; `/actuator/health/readiness` checks readiness state, PostgreSQL and configured private storage. The public health responses contain status only. SMTP availability is observed independently from readiness.
- `/actuator/prometheus` requires `Authorization: Bearer <METRICS_TOKEN>` with an independent opaque runtime token of at least 32 characters. Missing or invalid credentials return 401. Keep the token in the monitoring secret store. A blank token disables scraping. Example Prometheus scrape configuration with a mounted secret file:

```yaml
scrape_configs:
  - job_name: carelink
    metrics_path: /actuator/prometheus
    authorization:
      type: Bearer
      credentials_file: /run/secrets/carelink_metrics_token
    static_configs:
      - targets: ['app:10000']
```

Use the host address when the monitoring process runs outside the Compose network. Production uses ECS structured logging. Every HTTP response has `X-Request-Id`; API logs record the method, matched route template, status, duration and a keyed user-ID hash. The same ID appears in API error details and audit records. Request bodies, query values, email addresses and tokens are excluded from these logs. Never enable verbose SQL parameter logging.

| Metric | Meaning |
| --- | --- |
| `carelink_bookings_total` | Successfully committed bookings |
| `carelink_bookings_conflicts_total` | Booking conflicts from pending limits, held or unavailable slots |
| `carelink_login_failures_total` | Rejected sign-in requests by method |
| `carelink_payment_outcomes_total` | Captured, refunded and rejected demo payment operations |
| `carelink_outbox_pending` | Pending and retrying emails |
| `carelink_outbox_lag_seconds` | Age of oldest outstanding outbox row |
| `carelink_outbox_dead_letters` | Exhausted delivery attempts |
| `http_server_requests_seconds_*` | Request timing and counts by route template and status |
| `hikaricp_connections_*` | Connection utilization and waiting requests |
| `cache_gets_total`, `cache_size` | Public directory cache behavior |

Monitor readiness, elevated 5xx responses, delayed outbox messages, dead letters, database pool saturation and sustained latency. Establish alert thresholds from measured traffic and service targets. During a directory-cache listener outage the entries expire after 60 seconds. Each instance reserves one PostgreSQL connection for LISTEN; account for it in DB_POOL_MAX. Slot checkout still checks the live database.

## Backup and restore drill

Run a daily PostgreSQL custom-format backup, keep encrypted off-host copies according to your retention policy, and verify a scratch restore regularly (at least monthly and before each schema upgrade). These scripts target the fresh Compose project; pass `-E2E` / `--e2e` for the isolated test project. They use pg_dump and pg_restore inside the PostgreSQL container to avoid shell binary redirection corruption.

```powershell
.\deploy\scripts\backup-db.ps1
.\deploy\scripts\verify-restore.ps1 -Archive 'deploy/backups/<archive>.dump'
```

```bash
bash deploy/scripts/backup-db.sh
bash deploy/scripts/verify-restore.sh deploy/backups/<archive>.dump
```

The backup writes a SHA-256 sidecar in gitignored `deploy/backups/`. The drill restores to a randomly named separate database, checks Flyway history and account-row count, then deletes only that scratch database. It never modifies the live database. Schedule the backup with cron or Windows Task Scheduler under a restricted service account, and report failed exit codes to the operator. Keep the data-encryption key separately in a recoverable secure store. Dumps and file backups contain sensitive data and require encrypted, access-controlled storage.

For local file storage, coordinate a backup window: stop app writers, take the PostgreSQL dump, then use `docker compose --env-file deploy/.env.compose.local -f deploy/compose.yml cp app:/app/data/uploads <private-backup-directory>/uploads` to copy the stopped app's upload volume. Restart the app after completing the coordinated backup. S3 storage requires a coordinated protected bucket snapshot/versioned object backup; database storage contents are included in the PostgreSQL dump. An earlier directly launched container without an uploads volume may have files in its writable layer. Copy and verify these before replacing that container.

For recovery, restore the database into a new instance, restore the corresponding private files, configure the original data-encryption key, verify readiness and test synthetic sign-in/record access, then switch traffic after operator review. For a failed new migration, retain the existing application until the migration fault is understood. PostgreSQL transactional migrations roll back on failure; inspect Flyway history and fix forward. To return to a previous binary/schema, restore a verified pre-upgrade snapshot into an isolated instance and evaluate any writes made since the snapshot. Do not run `flyway clean` on a retained database or reuse a volume across PostgreSQL major versions.

## Common incidents

| Symptom | Investigation and recovery |
| --- | --- |
| Readiness DOWN, liveness UP | Check PostgreSQL health and documented storage availability. Verify service network/configuration, then observe readiness recovery. |
| DB pool contention | Review connection limits, waiters and slow queries. Account for the cache listener. Tune only against measured demand and DB capacity. |
| Email backlog | Check Mailpit/SMTP and outbox metrics. Examine dead-letter metadata without reading or logging health details. Restore delivery before controlled replay. |
| Slow directory reads | Check cache hit rates and PostgreSQL plans; verify LISTEN connectivity. The TTL bounds stale display data. |
| Unavailable download | Verify private object storage and matching metadata/key; restore the matching file from backup. |
| Repeated 401 or 403 | Check account verification, MFA, session expiry, hospital scope and request ID. Use audit search for investigation. |
| Unexpected 500 | Locate the request ID in structured logs; examine sanitized exception type, health and database metrics. Reproduce using synthetic data. |

The Render blueprint uses the production profile, readiness healthcheck, separately supplied database host/port/name and secrets, restricted metrics and the durable database file adapter for its existing ephemeral filesystem. No live Render deployment was changed by this phase. See [Render blueprint database properties](https://render.com/docs/blueprint-spec).
