#!/usr/bin/env bash
# Creates the database and the schema (db/admin/*.sql). Run by a DBA, before run.sh.
# Usage: PGHOST=... PGPORT=5432 PGUSER=<admin> PGPASSWORD=... ./create.sh <database> <schema> <owner-role>
set -euo pipefail
[ $# -eq 3 ] || { echo "usage: create.sh <database> <schema> <owner-role>" >&2; exit 2; }
for v in "$@"; do [[ "$v" =~ ^[a-z_][a-z0-9_]*$ ]] || { echo "names must be lower-case letters, digits, underscore" >&2; exit 2; }; done
DIR="$(cd "$(dirname "$0")/../admin" && pwd)"
psql -v ON_ERROR_STOP=1 -q -d postgres -v db="$1" -v owner="$3" -f "$DIR/01_create_database.sql"
psql -v ON_ERROR_STOP=1 -q -d "$1" -v schema="$2" -v owner="$3" -f "$DIR/02_create_schema.sql"
echo "done: database $1, schema $2, owner $3. Next: PGDATABASE=$1 ./run.sh $2"
