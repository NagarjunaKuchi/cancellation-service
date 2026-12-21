-- Read-only role for Superset (NOLOGIN here; the login/password is set when reporting is installed). Does nothing if the role exists.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'cs_reporting') THEN
        CREATE ROLE cs_reporting NOLOGIN;
    END IF;
END $$;
