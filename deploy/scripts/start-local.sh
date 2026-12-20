#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
if [[ "${1:-}" == "--in-memory" ]]; then
    export SPRING_PROFILES_ACTIVE=test
    backend_args=(-Dspring-boot.run.useTestClasspath=true)
else
    export SPRING_PROFILES_ACTIVE=dev
    : "${DB_URL:?Set DB_URL for the local PostgreSQL instance}"
    : "${DB_USERNAME:?Set DB_USERNAME}"
    : "${DB_PASSWORD:?Set DB_PASSWORD}"
    : "${JWT_SECRET:?Set JWT_SECRET}"
    backend_args=()
fi
export SERVER_ADDRESS=127.0.0.1 PORT=1327
(
    cd "$root/backend"
    exec bash ./mvnw "${backend_args[@]}" spring-boot:run
) &
backend_pid=$!
trap 'kill "$backend_pid" 2>/dev/null || true' EXIT
cd "$root/frontend"
npm run dev -- --host 127.0.0.1
