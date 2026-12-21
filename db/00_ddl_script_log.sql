-- 00_ddl_script_log.sql: DDL - table that records which scripts have been run (replaces Flyway's history table).
-- Run first. Every later script inserts its own name as its first statement, so running a script twice fails instead of duplicating data.
CREATE TABLE cs_db_script_log (
    script      varchar(100) PRIMARY KEY,
    applied_at  timestamptz  NOT NULL DEFAULT now()
);
INSERT INTO cs_db_script_log (script) VALUES ('00_ddl_script_log.sql');
