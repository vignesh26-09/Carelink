#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
project=carelink-dev; envfile=deploy/.env.compose.local; files=(-f deploy/compose.yml)
if [[ "${1:-}" == --e2e ]]; then project=carelink-e2e; envfile=deploy/.env.compose.e2e; files+=(-f deploy/compose.e2e.yml); shift; fi
compose=(docker compose --env-file "$envfile" -p "$project" "${files[@]}")
umask 077; directory="${1:-deploy/backups}"; mkdir -p "$directory"
id="$(openssl rand -hex 12)"; temporary="/tmp/carelink-$id.dump"; destination="$directory/carelink-$(date -u +%Y%m%d-%H%M%S)-$id.dump"
trap '"${compose[@]}" exec -T db rm -f -- "$temporary" >/dev/null' EXIT
"${compose[@]}" exec -T db pg_dump -U carelink -d carelink -Fc --no-owner --no-privileges -f "$temporary"
"${compose[@]}" exec -T db pg_restore --list "$temporary" >/dev/null
"${compose[@]}" cp "db:$temporary" "$destination"
(cd "$(dirname "$destination")"; if command -v sha256sum >/dev/null; then sha256sum "$(basename "$destination")"; else shasum -a 256 "$(basename "$destination")"; fi) > "$destination.sha256"
printf 'Verified archive: %s\n' "$destination"
