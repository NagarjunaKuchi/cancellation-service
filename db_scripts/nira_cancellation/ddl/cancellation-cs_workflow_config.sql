-- -------------------------------------------------------------------------------------------------
-- Database Name: nira_cancellation
-- Object Name  : cs_workflow_config
-- Purpose      : Versioned workflow definition (statuses, stages, actions, timers, queues). Cases pin a version.
--
-- Created      : Dec-2026 (initial schema)
--
-- Modified Date        Comments / Remarks
-- ------------------------------------------------------------------------------------------
-- ------------------------------------------------------------------------------------------

CREATE TABLE cs_workflow_config (
    version      integer      PRIMARY KEY,
    definition   jsonb        NOT NULL,
    state        varchar(10)  NOT NULL CHECK (state IN ('DRAFT','ACTIVE','RETIRED')),
    comment      varchar(500),
    created_at   timestamptz  NOT NULL DEFAULT now(),
    created_by   varchar(254),
    activated_at timestamptz
);
CREATE UNIQUE INDEX uq_cs_workflow_one_active ON cs_workflow_config ((true)) WHERE state = 'ACTIVE';
COMMENT ON TABLE cs_workflow_config IS 'Versioned workflow definition (statuses, stages, actions, timers, queues). Cases pin a version.';
