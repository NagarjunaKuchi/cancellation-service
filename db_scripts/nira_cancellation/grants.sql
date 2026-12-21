-- Privileges. Run after ddl.sql. psql variables: dbname, schema, appuser.
-- The application login gets data access only. It is NOT the owner of the tables.
SET search_path TO :"schema";
GRANT CONNECT ON DATABASE :"dbname" TO :"appuser";
GRANT USAGE ON SCHEMA :"schema" TO :"appuser";
GRANT SELECT, INSERT, UPDATE, DELETE, REFERENCES ON ALL TABLES IN SCHEMA :"schema" TO :"appuser";
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA :"schema" TO :"appuser";
ALTER DEFAULT PRIVILEGES IN SCHEMA :"schema" GRANT SELECT, INSERT, UPDATE, DELETE, REFERENCES ON TABLES TO :"appuser";
ALTER DEFAULT PRIVILEGES IN SCHEMA :"schema" GRANT USAGE, SELECT ON SEQUENCES TO :"appuser";

-- The service creates the next monthly cs_case_event partitions through these functions (see cs_ensure_event_partition: SECURITY DEFINER).
REVOKE EXECUTE ON FUNCTION cs_ensure_event_partition(date), cs_ensure_event_partitions(integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION cs_ensure_event_partition(date), cs_ensure_event_partitions(integer) TO :"appuser";

-- Superset: read access to the views only (never the tables: they hold NIN/AIN).
GRANT USAGE ON SCHEMA :"schema" TO cs_reporting;
GRANT SELECT ON v_case_summary, v_stage_activity, v_timer_due, v_case_events, v_rpt_submissions, v_rpt_stages TO cs_reporting;
