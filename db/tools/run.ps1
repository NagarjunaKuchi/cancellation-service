# Runs the db\*.sql scripts in order against one PostgreSQL schema (needs psql on the PATH).
# Usage:  $env:PGHOST='...'; $env:PGDATABASE='cancellation'; $env:PGUSER='...'; $env:PGPASSWORD='...'; .\run.ps1 [-Schema cancellation]
param([string]$Schema = 'public')
$ErrorActionPreference = 'Stop'
if ($Schema -notmatch '^[a-z_][a-z0-9_]*$') { throw 'schema must be lower-case letters, digits, underscore' }
$env:PGOPTIONS = "-c search_path=$Schema"
if ((& psql -Atq -c "SELECT 1 FROM pg_namespace WHERE nspname = '$Schema'") -ne '1') { throw "schema $Schema does not exist: create it first (db\tools\create.ps1)" }
Get-ChildItem (Join-Path $PSScriptRoot '..') -Filter '[0-9][0-9]_*.sql' | Sort-Object Name | ForEach-Object {
  Write-Host "running $($_.Name)"
  & psql -v ON_ERROR_STOP=1 -q -1 -f $_.FullName; if ($LASTEXITCODE) { throw "$($_.Name) failed" }
}
Write-Host "done: schema $Schema"
