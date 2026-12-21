#!/usr/bin/env bash
# Runs the db/*.sql scripts in order against one PostgreSQL schema. Each script is one transaction; the first failure stops the run.
# Usage:  PGHOST=... PGPORT=5432 PGDATABASE=cancellation PGUSER=... PGPASSWORD=... ./run.sh [schema]   (default schema: public)
# The schema is created if missing. Nothing is dropped or overwritten: a script that was already run is rejected by cs_db_script_log.
set -euo pipefail
SCHEMA="${1:-public}"
[[ "$SCHEMA" =~ ^[a-z_][a-z0-9_]*$ ]] || { echo "schema must be lower-case letters, digits, underscore" >&2; exit 2; }
DIR="$(cd "$(dirname "$0")/.." && pwd)"
export PGOPTIONS="-c search_path=${SCHEMA}"
psql -v ON_ERROR_STOP=1 -q -c "CREATE SCHEMA IF NOT EXISTS ${SCHEMA}"
for f in "$DIR"/[0-9][0-9]_*.sql; do
  echo "running $(basename "$f")"
  psql -v ON_ERROR_STOP=1 -q -1 -f "$f"
done
echo "done: schema ${SCHEMA}"
