#!/bin/sh
set -eu

# Accept Render's DATABASE_URL when an explicit JDBC URL was not supplied.
if [ -z "${DB_URL:-}" ] && [ -n "${DATABASE_URL:-}" ]; then
    case "$DATABASE_URL" in
        jdbc:*) DB_URL=$DATABASE_URL ;;
        postgres://*) DB_URL="jdbc:postgresql://${DATABASE_URL#postgres://}" ;;
        *) DB_URL="jdbc:$DATABASE_URL" ;;
    esac
    export DB_URL
fi

exec java -jar /app/app.jar
