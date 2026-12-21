-- -------------------------------------------------------------------------------------------------
-- Database Name: nira_cancellation
-- Object Name  : cs_assignment_cursor
-- Purpose      : Round-robin position per assignment pool.
--
-- Created      : Dec-2026 (initial schema)
--
-- Modified Date        Comments / Remarks
-- ------------------------------------------------------------------------------------------
-- ------------------------------------------------------------------------------------------

CREATE TABLE cs_assignment_cursor (
    pool_key     varchar(120) PRIMARY KEY,
    last_user_id varchar(100),
    updated_at   timestamptz  NOT NULL DEFAULT now()
);
