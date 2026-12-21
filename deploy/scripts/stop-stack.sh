#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
project=carelink-dev; file=deploy/.env.compose.local; compose=(-f deploy/compose.yml)
if [[ "${1:-}" == --e2e ]]; then project=carelink-e2e; file=deploy/.env.compose.e2e; compose+=(-f deploy/compose.e2e.yml); fi
docker compose --env-file "$file" -p "$project" "${compose[@]}" stop
