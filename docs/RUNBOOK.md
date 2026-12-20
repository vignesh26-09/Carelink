# Local runbook

Use the repository root for deployment commands.

| Task | Command or action |
| --- | --- |
| Development startup on Windows | `./deploy/scripts/start-local.ps1 -InMemory` for temporary test data |
| Development startup on Linux/macOS | `bash deploy/scripts/start-local.sh --in-memory` |
| Build combined image | `docker build -f deploy/Dockerfile -t carelink:local .` |
| Start existing database | `docker start carelink-local-db-1` |
| Existing Windows Docker app | `./deploy/scripts/start-docker-app.ps1` with private mail configuration |
| Health smoke test | `./deploy/sample-test-runs/Smoke-Test.ps1` |
| Inspect app logs | `docker logs --tail 80 carelink-app` |
| Stop local containers | `docker stop carelink-app carelink-local-db-1` |

On Linux/macOS, `make up` uses the local Compose configuration with the required database password and JWT key in the environment. It uses the existing development profile while Flyway is pending. See [LOCAL-RUN.md](LOCAL-RUN.md) for migration commands and credential settings.

The named PostgreSQL volume holds the local data. Stopping containers preserves the volume. Before upgrading a populated database, create a backup with `pg_dump`; verify a restore in a separate database before using it. A formal scheduled backup, migration rollback and readiness runbook will follow the database and deployment phases.
