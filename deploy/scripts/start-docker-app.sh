#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$root"
: "${DB_PASSWORD:?Set DB_PASSWORD for PostgreSQL}"
: "${JWT_SECRET:?Set JWT_SECRET}"
: "${DATA_ENCRYPTION_KEY:?Set DATA_ENCRYPTION_KEY}"
export CARELINK_DOCKER_DB_PASSWORD="$DB_PASSWORD"
docker compose -f deploy/compose.postgres.yaml up -d --wait db
docker build -f deploy/Dockerfile -t carelink:local .
docker compose -f deploy/compose.postgres.yaml -f deploy/compose.app.yaml up -d app
