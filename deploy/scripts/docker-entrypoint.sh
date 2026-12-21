#!/bin/sh
set -eu

# Prefer the individual Render database properties so JDBC receives no URL userinfo.
if [ -z "${DB_URL:-}" ] && [ -n "${DB_HOST:-}" ]; then
    DB_URL="jdbc:postgresql://${DB_HOST}:${DB_PORT:-5432}/${DB_NAME:?Set DB_NAME}"
    export DB_URL
elif [ -z "${DB_URL:-}" ] && [ -n "${DATABASE_URL:-}" ]; then
    case "$DATABASE_URL" in
        jdbc:*) DB_URL=$DATABASE_URL ;;
        postgres://*|postgresql://*)
            location=${DATABASE_URL#*://}
            location=${location##*@}
            DB_URL="jdbc:postgresql://$location" ;;
        *) printf 'Unsupported database URL format.\n' >&2; exit 1 ;;
    esac
    export DB_URL
fi

exec java -jar /app/app.jar
