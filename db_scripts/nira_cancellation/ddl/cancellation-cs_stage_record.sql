-- -------------------------------------------------------------------------------------------------
-- Database Name: nira_cancellation
-- Object Name  : cs_stage_record
-- Purpose      : One row per stage visit (notice, interview, district review, escalation, reversal, ...).
--
-- Created      : Dec-2026 (initial schema)
--
-- Modified Date        Comments / Remarks
-- ------------------------------------------------------------------------------------------
-- ------------------------------------------------------------------------------------------

CREATE TABLE cs_stage_record (
    case_id          uuid         NOT NULL REFERENCES cs_case (id),
    seq              integer      NOT NULL,
    stage_code       varchar(50)  NOT NULL,
    state            varchar(6)   NOT NULL CHECK (state IN ('OPEN','CLOSED')),
    assigned_to_id   varchar(100),
    assigned_to_name varchar(200),
    assigned_to_role varchar(50),
    unit_type        varchar(30),
    unit_code        varchar(80),
    opened_at        timestamptz  NOT NULL DEFAULT now(),
    opened_by        varchar(100),
    due_at           timestamptz,
    extended_count   integer      NOT NULL DEFAULT 0,
    outcome          varchar(50),
    comments         text,
    closed_at        timestamptz,
    closed_by        varchar(100),
    data             jsonb        NOT NULL DEFAULT '{}'::jsonb,
    PRIMARY KEY (case_id, seq)
);
CREATE INDEX ix_cs_stage_open_due ON cs_stage_record (stage_code, due_at) WHERE state = 'OPEN' AND due_at IS NOT NULL;
CREATE INDEX ix_cs_stage_unit ON cs_stage_record (unit_type, unit_code, stage_code);
CREATE INDEX ix_cs_stage_code ON cs_stage_record (stage_code, outcome);
COMMENT ON TABLE cs_stage_record IS 'One row per stage visit. Stage-specific fields in data (validated against the stage field schema in the workflow config).';
