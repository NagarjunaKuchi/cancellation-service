-- Creates the database and the schema if they do not exist. Run by the DB super user, connected to the default database.
-- psql variables: dbname, schema, su_user.
SELECT format('CREATE DATABASE %I ENCODING ''UTF8'' TEMPLATE template0 OWNER %I', :'dbname', :'su_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = :'dbname')
\gexec

\c :"dbname"

CREATE SCHEMA IF NOT EXISTS :"schema" AUTHORIZATION :"su_user";
ALTER DATABASE :"dbname" SET search_path TO :"schema", pg_catalog, public;
COMMENT ON DATABASE :"dbname" IS 'NIRA Cancellation Services: stop-listing and cancellation cases, workflow configuration, audit log, outbox';
