-- 07_ddl_created_by_name.sql: DDL + backfill - cs_case.created_by_name
-- Run once, in file order, as one transaction (see db/README.md). The next line fails if this script was already run.
INSERT INTO cs_db_script_log (script) VALUES ('07_ddl_created_by_name.sql');

-- Readable name next to the created_by user id (the id stays as it is). Cases are created by the reporter, so existing rows take the reporter's name.
ALTER TABLE cs_case ADD COLUMN created_by_name varchar(200);
UPDATE cs_case SET created_by_name = reporter_name WHERE created_by = reporter_id;
