-- Creates the database and the schema, both named cancellation, if they do not exist.
-- Run by the DB super user, connected to the default database. psql variable: su_user.
SELECT format('CREATE DATABASE cancellation ENCODING ''UTF8'' TEMPLATE template0 OWNER %I', :'su_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'cancellation')
\gexec

\c cancellation

CREATE SCHEMA IF NOT EXISTS cancellation AUTHORIZATION :"su_user";
ALTER DATABASE cancellation SET search_path TO cancellation, pg_catalog, public;
COMMENT ON DATABASE cancellation IS 'NIRA Cancellation Services: stop-listing and cancellation cases, workflow configuration, audit log, outbox';
