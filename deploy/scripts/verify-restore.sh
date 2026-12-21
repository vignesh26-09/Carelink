#!/usr/bin/env bash
set -euo pipefail
project=carelink-dev; envfile=deploy/.env.compose.local; files=(-f deploy/compose.yml)
if [[ "${1:-}" == --e2e ]]; then project=carelink-e2e; envfile=deploy/.env.compose.e2e; files+=(-f deploy/compose.e2e.yml); shift; fi
: "${1:?Provide a pg_dump archive}"
source="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
if [[ -f "$source.sha256" ]]; then (cd "$(dirname "$source")"; if command -v sha256sum >/dev/null; then sha256sum -c "$(basename "$source").sha256"; else shasum -a 256 -c "$(basename "$source").sha256"; fi); fi
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
compose=(docker compose --env-file "$envfile" -p "$project" "${files[@]}")
id="$(openssl rand -hex 12)"; database="restore_$id"; temporary="/tmp/carelink-$id.dump"; created=false
cleanup(){ if [[ "$created" == true ]]; then "${compose[@]}" exec -T db dropdb -U carelink "$database" >/dev/null; fi; "${compose[@]}" exec -T db rm -f -- "$temporary" >/dev/null; }
trap cleanup EXIT
"${compose[@]}" cp "$source" "db:$temporary"
"${compose[@]}" exec -T db createdb -U carelink "$database"; created=true
"${compose[@]}" exec -T db pg_restore -U carelink --exit-on-error --no-owner --no-privileges -d "$database" "$temporary"
"${compose[@]}" exec -T db psql -v ON_ERROR_STOP=1 -U carelink -d "$database" -c 'SELECT count(*) AS applied_migrations FROM flyway_schema_history WHERE success; SELECT count(*) AS account_rows FROM accounts;'
printf 'Scratch restore verified.\n'
