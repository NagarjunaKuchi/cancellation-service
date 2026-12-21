-- admin/01_create_database.sql: creates the database. Run ONCE by a DBA (a role with CREATEDB), connected to the maintenance database "postgres",
-- before anything else. Does nothing if the database exists. The owner role (the login the service uses) must already exist.
-- psql -v ON_ERROR_STOP=1 -d postgres -v db=cancellation -v owner=cancellation_app -f admin/01_create_database.sql
SELECT format('CREATE DATABASE %I OWNER %I ENCODING ''UTF8''', :'db', :'owner')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = :'db')
\gexec
