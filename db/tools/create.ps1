# Creates the database and the schema (db\admin\*.sql). Run by a DBA, before run.ps1. Needs psql on the PATH and PGHOST/PGUSER/PGPASSWORD set.
# Usage: .\create.ps1 -Database cancellation -Schema cancellation -Owner cancellation_app
param([Parameter(Mandatory)][string]$Database, [Parameter(Mandatory)][string]$Schema, [Parameter(Mandatory)][string]$Owner)
$ErrorActionPreference = 'Stop'
foreach ($v in $Database, $Schema, $Owner) { if ($v -notmatch '^[a-z_][a-z0-9_]*$') { throw 'names must be lower-case letters, digits, underscore' } }
$dir = Join-Path $PSScriptRoot '..\admin'
& psql -v ON_ERROR_STOP=1 -q -d postgres -v "db=$Database" -v "owner=$Owner" -f (Join-Path $dir '01_create_database.sql'); if ($LASTEXITCODE) { throw 'create database failed' }
& psql -v ON_ERROR_STOP=1 -q -d $Database -v "schema=$Schema" -v "owner=$Owner" -f (Join-Path $dir '02_create_schema.sql'); if ($LASTEXITCODE) { throw 'create schema failed' }
Write-Host "done: database $Database, schema $Schema. Next: `$env:PGDATABASE='$Database'; .\run.ps1 -Schema $Schema"
