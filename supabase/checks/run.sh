#!/usr/bin/env bash
# Applies every migration to a new, empty, throwaway database and runs the checks next to this file. Takes a few seconds.
#   supabase/checks/run.sh        needs a local Postgres 16 and the right to make databases and roles (PGHOST, PGPORT, PGUSER as usual)
# It never talks to Supabase: it stops unless the server is on this computer.
set -euo pipefail
cd "$(dirname "$0")"
case "${PGHOST:-/}" in /* | localhost | 127.0.0.1) ;; *) echo "PGHOST must be this computer, not $PGHOST" >&2; exit 1 ;; esac
[ -z "${PGSERVICE:-}${DATABASE_URL:-}" ] || { echo "Unset PGSERVICE and DATABASE_URL: this check is for a local database only" >&2; exit 1; }
db="memix_check_$$"
export PGDATABASE=postgres PGOPTIONS="--client-min-messages=warning"
psql -qXc "create database $db"
trap 'PGDATABASE=postgres psql -qXc "drop database $db"' EXIT
export PGDATABASE=$db
psql -qX -v ON_ERROR_STOP=1 -f supabase_stub.sql
for migration in "${MIGRATIONS:-../migrations}"/*.sql; do
  psql -qX -v ON_ERROR_STOP=1 -f "$migration" >/dev/null || { echo "FAILED: $(basename "$migration")" >&2; exit 1; }
done
echo "ok: all migrations apply to an empty database"
export PGOPTIONS="--client-min-messages=notice"
for check in feature_flags.sql publishing.sql accounts.sql; do psql -qXAt -v ON_ERROR_STOP=1 -f "$check" 2>&1 | sed -E '/^$/d; s/^psql:[^ ]+ NOTICE:  //'; done
# What the intake script writes must pass the same rules.
psql -qX -v ON_ERROR_STOP=1 -f ../../content/intake/fixtures/load.sql >/dev/null
echo "ok: the intake script's fixture batch loads"
