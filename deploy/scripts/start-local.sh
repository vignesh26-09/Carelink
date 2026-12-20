#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
export SPRING_PROFILES_ACTIVE=local
: "${DB_URL:?Set DB_URL}"
: "${DB_USERNAME:?Set DB_USERNAME}"
: "${DB_PASSWORD:?Set DB_PASSWORD}"
: "${JWT_SECRET:?Set JWT_SECRET}"
: "${DATA_ENCRYPTION_KEY:?Set DATA_ENCRYPTION_KEY}"
backend_args=(-Dspring-boot.run.jvmArguments=-Duser.timezone=UTC)
export SERVER_ADDRESS=127.0.0.1 PORT=1327
(
    cd "$root/backend"
    exec bash ./mvnw "${backend_args[@]}" spring-boot:run
) &
backend_pid=$!
trap 'kill "$backend_pid" 2>/dev/null || true' EXIT
cd "$root/frontend"
npm run dev -- --host 127.0.0.1
