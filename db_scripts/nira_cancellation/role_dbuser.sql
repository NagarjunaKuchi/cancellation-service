-- Application login used by cancellation-service (DML only, see grants.sql). Run by the DB super user, connected to the default database.
-- psql variables: appuser, dbuserpwd (plain text; quoted by the script). Does nothing if the role exists.
SELECT format('CREATE ROLE %I WITH INHERIT LOGIN PASSWORD %L', :'appuser', :'dbuserpwd')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'appuser')
\gexec
