#!/usr/bin/env bash
# Deploys the cancellation database (schema cancellation): roles, database and schema, DDL, grants, seed data.
# The database and schema names are fixed; they are not settings.
# Usage:  export SU_USER_PWD=... DBUSER_PWD=...   then   bash deploy.sh deploy.properties
# Run it from this folder. Needs psql. Nothing is dropped unless DROP_EXISTING=1.
set -euo pipefail
properties_file="${1:-}"
if [ -z "$properties_file" ] || [ ! -f "$properties_file" ]; then
  echo "$(date '+%m/%d/%Y %H:%M:%S'): property file not found. Usage: bash deploy.sh deploy.properties" >&2; exit 1
fi
while IFS='=' read -r key value; do
  [[ -z "$key" || "$key" == \#* ]] && continue
  key=$(echo "$key" | tr '.' '_')
  if [ -z "${!key:-}" ]; then eval "${key}=\${value}"; fi        # an exported variable wins over the file
done < "$properties_file"
: "${SU_USER_PWD:?export SU_USER_PWD before running}"
: "${DBUSER_PWD:?export DBUSER_PWD before running}"
for v in APP_USER; do
  [[ "${!v}" =~ ^[a-z_][a-z0-9_]*$ ]] || { echo "$v must be lower-case letters, digits, underscore" >&2; exit 2; }
done

export PGPASSWORD="$SU_USER_PWD"
SU="psql -v ON_ERROR_STOP=1 --username=$SU_USER --host=$DB_SERVERIP --port=$DB_PORT"
DB_NAME=cancellation
SCHEMA_NAME=cancellation
VARS="-v appuser=$APP_USER -v su_user=$SU_USER"

if [ "${DROP_EXISTING:-0}" == 1 ]; then
  echo "$(date '+%m/%d/%Y %H:%M:%S'): DROP_EXISTING=1 - dropping database $DB_NAME and role $APP_USER"
  echo "SELECT count(pg_terminate_backend(pid)) FROM pg_stat_activity WHERE datname = 'cancellation' AND pid <> pg_backend_pid()" | $SU --dbname="$DEFAULT_DB_NAME" -t
  $SU --dbname="$DEFAULT_DB_NAME" $VARS -f drop_db.sql
  $SU --dbname="$DEFAULT_DB_NAME" $VARS -f drop_role.sql
fi

echo "$(date '+%m/%d/%Y %H:%M:%S'): creating roles"
$SU --dbname="$DEFAULT_DB_NAME" $VARS -v dbuserpwd="$DBUSER_PWD" -f role_dbuser.sql
$SU --dbname="$DEFAULT_DB_NAME" -f role_reporting.sql

echo "$(date '+%m/%d/%Y %H:%M:%S'): creating database $DB_NAME and schema $SCHEMA_NAME"
$SU --dbname="$DEFAULT_DB_NAME" $VARS -f db.sql

echo "$(date '+%m/%d/%Y %H:%M:%S'): deploying DDL"
$SU --dbname="$DB_NAME" $VARS -f ddl.sql
$SU --dbname="$DB_NAME" $VARS -f grants.sql

if [ "${DML_FLAG:-0}" == 1 ]; then
  echo "$(date '+%m/%d/%Y %H:%M:%S'): deploying DML (seed data) for $DB_NAME"
  $SU --dbname="$DB_NAME" $VARS -a -b -f dml.sql
fi
echo "$(date '+%m/%d/%Y %H:%M:%S'): done. Service settings: DB_URL=jdbc:postgresql://$DB_SERVERIP:$DB_PORT/$DB_NAME  DB_USER=$APP_USER  DB_SCHEMA=$SCHEMA_NAME"
