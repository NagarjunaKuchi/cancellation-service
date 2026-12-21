-- admin/02_create_schema.sql: creates the schema inside the database. Run ONCE by the database owner or a DBA, connected to the new database.
-- Does nothing if the schema exists. Use the same name as DB_SCHEMA / config.dbSchema in the service.
-- psql -v ON_ERROR_STOP=1 -d cancellation -v schema=cancellation -v owner=cancellation_app -f admin/02_create_schema.sql
CREATE SCHEMA IF NOT EXISTS :"schema" AUTHORIZATION :"owner";
