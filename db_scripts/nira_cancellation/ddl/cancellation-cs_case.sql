-- -------------------------------------------------------------------------------------------------
-- Database Name: nira_cancellation
-- Object Name  : cs_case
-- Purpose      : One row per case: current status and assignee. History lives in cs_case_event.
--
-- Created      : Dec-2026 (initial schema)
--
-- Modified Date        Comments / Remarks
-- ------------------------------------------------------------------------------------------
-- 18-Dec-2026          column created_by_name added (readable name next to created_by)
-- ------------------------------------------------------------------------------------------

CREATE TABLE cs_case (
    id                   uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id       varchar(30)  NOT NULL UNIQUE,
    id_type              varchar(3)   NOT NULL CHECK (id_type IN ('NIN','AIN')),
    id_value             varchar(50)  NOT NULL,
    date_of_birth        date,
    status               varchar(50)  NOT NULL,
    workflow_version     integer      NOT NULL REFERENCES cs_workflow_config (version),
    reason_code          varchar(80)  NOT NULL,
    reason_comment       text,
    requesting_entity    varchar(80)  NOT NULL,
    requesting_entity_other varchar(200),
    reporter_id          varchar(100) NOT NULL,
    reporter_name        varchar(200),
    contact_email        varchar(254),
    contact_country_code varchar(10),
    contact_phone        varchar(30),
    assigned_to_id       varchar(100),
    assigned_to_name     varchar(200),
    assigned_to_role     varchar(50),
    assigned_at          timestamptz,
    stage_due_at         timestamptz,
    owner_id             varchar(100),
    owner_name           varchar(200),
    owner_role           varchar(50),
    attrs                jsonb        NOT NULL DEFAULT '{}'::jsonb,
    closed_at            timestamptz,
    idempotency_key      varchar(100),
    version              bigint       NOT NULL DEFAULT 0,
    created_at           timestamptz  NOT NULL DEFAULT now(),
    created_by           varchar(100) NOT NULL,
    updated_at           timestamptz  NOT NULL DEFAULT now(),
    updated_by           varchar(100),
    CONSTRAINT ck_cs_case_other_entity CHECK (requesting_entity <> 'OTHER' OR requesting_entity_other IS NOT NULL),
    CONSTRAINT ck_cs_case_other_reason CHECK (reason_code <> 'OTHER' OR (reason_comment IS NOT NULL AND length(btrim(reason_comment)) > 0)),
    created_by_name      varchar(200)
);
-- One open case per NIN/AIN
CREATE UNIQUE INDEX uq_cs_case_open_id ON cs_case (id_type, id_value) WHERE closed_at IS NULL;
CREATE UNIQUE INDEX uq_cs_case_idem ON cs_case (idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX ix_cs_case_queue ON cs_case (status, assigned_to_id);
CREATE INDEX ix_cs_case_assignee ON cs_case (assigned_to_id, status);
CREATE INDEX ix_cs_case_owner ON cs_case (owner_id, status) WHERE owner_id IS NOT NULL;
CREATE INDEX ix_cs_case_reporter ON cs_case (reporter_id, created_at DESC);
CREATE INDEX ix_cs_case_id_value ON cs_case (id_value);
CREATE INDEX ix_cs_case_due ON cs_case (stage_due_at) WHERE stage_due_at IS NOT NULL;
CREATE INDEX ix_cs_case_created ON cs_case (created_at DESC);
COMMENT ON TABLE cs_case IS 'One row per case: current status and assignee. History lives in cs_case_event.';
