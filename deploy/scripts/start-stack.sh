#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$root"
project=carelink-dev
file=deploy/.env.compose.local
compose=(-f deploy/compose.yml)
if [[ "${1:-}" == --e2e ]]; then
  project=carelink-e2e; file=deploy/.env.compose.e2e; compose+=(-f deploy/compose.e2e.yml)
fi
if [[ ! -f "$file" ]]; then
  umask 077
  {
    for key in DB_PASSWORD JWT_SECRET DATA_ENCRYPTION_KEY METRICS_TOKEN CARELINK_SEED_DOCTOR_PASSWORD CARELINK_SEED_ADMIN_PASSWORD; do
      printf '%s=%s\n' "$key" "$(openssl rand -hex 32)"
    done
    if [[ "$project" == carelink-e2e ]]; then printf 'CARELINK_PORT=10001\nMAILPIT_UI_PORT=8026\n'; fi
  } > "$file"
fi
docker compose --env-file "$file" -p "$project" "${compose[@]}" up -d --build --wait --wait-timeout 120
printf 'CareLink is ready. Local credentials are in %s (gitignored).\n' "$file"
