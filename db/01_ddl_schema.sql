-- 01_ddl_schema.sql: DDL - sequence, tables, constraints, indexes, append-only trigger, reporting role
-- Run once, in file order, as one transaction (see db/README.md). The next line fails if this script was already run.
INSERT INTO cs_db_script_log (script) VALUES ('01_ddl_schema.sql');

-- NIRA Cancellation Services - core schema
-- Design: current state (cs_case) + generic stage records + append-only event log.
-- Workflow rules, reasons, templates and timers are DATA (cs_workflow_config, cs_ref_data).

CREATE SEQUENCE cs_application_seq START 1;

-- ---------------------------------------------------------------------------
-- Master / configuration data
-- ---------------------------------------------------------------------------
CREATE TABLE cs_ref_data (
    type        varchar(40)  NOT NULL,
    code        varchar(80)  NOT NULL,
    label       varchar(400) NOT NULL,
    active      boolean      NOT NULL DEFAULT true,
    sort_order  integer      NOT NULL DEFAULT 0,
    meta        jsonb        NOT NULL DEFAULT '{}'::jsonb,
    updated_at  timestamptz  NOT NULL DEFAULT now(),
    updated_by  varchar(254),
    PRIMARY KEY (type, code)
);
COMMENT ON TABLE cs_ref_data IS 'All master data: reasons, entities, org units, document requirements, notification templates, settings';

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

-- ---------------------------------------------------------------------------
-- Case (current state)
-- ---------------------------------------------------------------------------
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
    CONSTRAINT ck_cs_case_other_reason CHECK (reason_code <> 'OTHER' OR (reason_comment IS NOT NULL AND length(btrim(reason_comment)) > 0))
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

-- ---------------------------------------------------------------------------
-- Stage records (notice, interview, district review, escalation, reversal, ...)
-- ---------------------------------------------------------------------------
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

-- ---------------------------------------------------------------------------
-- Event log (append-only, monthly partitions)
-- ---------------------------------------------------------------------------
CREATE TABLE cs_case_event (
    id             bigint       GENERATED ALWAYS AS IDENTITY,
    case_id        uuid         NOT NULL,
    event_seq      integer      NOT NULL,
    action         varchar(60)  NOT NULL,
    from_status    varchar(50),
    to_status      varchar(50),
    actor_id       varchar(100),
    actor_name     varchar(200),
    actor_role     varchar(50),
    comment        text,
    details        jsonb        NOT NULL DEFAULT '{}'::jsonb,
    correlation_id varchar(64),
    at             timestamptz  NOT NULL DEFAULT now(),
    PRIMARY KEY (id, at)
) PARTITION BY RANGE (at);
CREATE INDEX ix_cs_event_case ON cs_case_event (case_id, at);
COMMENT ON TABLE cs_case_event IS 'Append-only history and audit log. Partitioned by month; old partitions can be archived.';

CREATE FUNCTION cs_event_immutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'cs_case_event is append-only (% not allowed)', TG_OP USING ERRCODE = '42501';
END $$;
CREATE TRIGGER trg_cs_event_no_update BEFORE UPDATE OR DELETE ON cs_case_event
    FOR EACH ROW EXECUTE FUNCTION cs_event_immutable();

CREATE FUNCTION cs_ensure_event_partition(p_month date) RETURNS text LANGUAGE plpgsql AS $$
DECLARE
    v_start date := date_trunc('month', p_month)::date;
    v_end   date := (date_trunc('month', p_month) + interval '1 month')::date;
    v_name  text := format('cs_case_event_%s', to_char(v_start, 'YYYY_MM'));
BEGIN
    IF to_regclass(v_name) IS NULL THEN
        EXECUTE format('CREATE TABLE %I PARTITION OF cs_case_event FOR VALUES FROM (%L) TO (%L)', v_name, v_start, v_end);
    END IF;
    RETURN v_name;
END $$;

CREATE FUNCTION cs_ensure_event_partitions(p_months_ahead integer) RETURNS integer LANGUAGE plpgsql AS $$
DECLARE i integer;
BEGIN
    FOR i IN -1..p_months_ahead LOOP
        PERFORM cs_ensure_event_partition((current_date + (i || ' month')::interval)::date);
    END LOOP;
    RETURN p_months_ahead + 2;
END $$;
SELECT cs_ensure_event_partitions(12);

-- ---------------------------------------------------------------------------
-- Documents (metadata only; content in the object store)
-- ---------------------------------------------------------------------------
CREATE TABLE cs_document (
    id            uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    case_id       uuid         REFERENCES cs_case (id),
    stage_seq     integer,
    doc_type      varchar(80)  NOT NULL,
    file_name     varchar(255) NOT NULL,
    content_type  varchar(100) NOT NULL,
    size_bytes    bigint       NOT NULL CHECK (size_bytes >= 0),
    object_key    varchar(400) NOT NULL,
    checksum_sha256 char(64)   NOT NULL,
    state         varchar(8)   NOT NULL DEFAULT 'STAGED' CHECK (state IN ('STAGED','ATTACHED','DELETED')),
    uploaded_by   varchar(100) NOT NULL,
    uploaded_at   timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ck_cs_doc_attached CHECK (state <> 'ATTACHED' OR case_id IS NOT NULL)
);
CREATE INDEX ix_cs_document_case ON cs_document (case_id, stage_seq) WHERE case_id IS NOT NULL;
CREATE INDEX ix_cs_document_staged ON cs_document (uploaded_at) WHERE state = 'STAGED';

-- ---------------------------------------------------------------------------
-- Assignment cursor (round-robin position per pool)
-- ---------------------------------------------------------------------------
CREATE TABLE cs_assignment_cursor (
    pool_key     varchar(120) PRIMARY KEY,
    last_user_id varchar(100),
    updated_at   timestamptz  NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------------
-- Transactional outbox (notifications and ID-system calls)
-- ---------------------------------------------------------------------------
CREATE TABLE cs_outbox (
    id              bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    case_id         uuid         NOT NULL,
    kind            varchar(30)  NOT NULL,
    payload         jsonb        NOT NULL,
    state           varchar(8)   NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING','SENT','FAILED','DEAD')),
    attempts        integer      NOT NULL DEFAULT 0,
    next_attempt_at timestamptz  NOT NULL DEFAULT now(),
    last_error      text,
    dedupe_key      varchar(200) NOT NULL UNIQUE,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    sent_at         timestamptz
);
CREATE INDEX ix_cs_outbox_due ON cs_outbox (next_attempt_at) WHERE state IN ('PENDING','FAILED');

-- ---------------------------------------------------------------------------
-- Application id generator
-- ---------------------------------------------------------------------------
CREATE FUNCTION cs_next_application_id() RETURNS varchar LANGUAGE plpgsql AS $$
DECLARE v_prefix text;
BEGIN
    SELECT coalesce((SELECT label FROM cs_ref_data WHERE type = 'SETTING' AND code = 'APPLICATION_ID_PREFIX'), 'CSP') INTO v_prefix;
    RETURN v_prefix || '-' || to_char(now(), 'YYYY') || '-' || lpad(nextval('cs_application_seq')::text, 9, '0');
END $$;

-- ---------------------------------------------------------------------------
-- Reporting views (read-only role for Superset)
-- ---------------------------------------------------------------------------
CREATE VIEW v_case_summary AS
SELECT c.application_id,
       c.id_type,
       c.status,
       c.reason_code,
       coalesce(r.label, c.reason_code)  AS reason,
       c.requesting_entity,
       c.assigned_to_role,
       c.assigned_to_name,
       c.created_at,
       c.closed_at,
       (c.stage_due_at)                  AS stage_due_at,
       date_part('day', now() - c.created_at)::int AS age_days,
       c.attrs ->> 'district'            AS district
FROM cs_case c
LEFT JOIN cs_ref_data r ON r.type = 'STOPLIST_REASON' AND r.code = c.reason_code;

CREATE VIEW v_stage_activity AS
SELECT s.stage_code,
       c.application_id,
       s.seq,
       s.state,
       s.outcome,
       s.unit_type,
       s.unit_code,
       s.assigned_to_role,
       s.opened_at,
       s.closed_at,
       s.due_at,
       s.extended_count,
       CASE WHEN s.closed_at IS NOT NULL
            THEN round(extract(epoch FROM (s.closed_at - s.opened_at)) / 86400.0, 2) END AS duration_days
FROM cs_stage_record s
JOIN cs_case c ON c.id = s.case_id;

CREATE VIEW v_timer_due AS
SELECT c.application_id,
       s.stage_code,
       c.status,
       s.due_at,
       date_part('day', s.due_at - now())::int AS days_remaining,
       s.extended_count,
       s.assigned_to_name
FROM cs_stage_record s
JOIN cs_case c ON c.id = s.case_id
WHERE s.state = 'OPEN' AND s.due_at IS NOT NULL;

CREATE VIEW v_case_events AS
SELECT c.application_id, e.event_seq, e.action, e.from_status, e.to_status,
       e.actor_role, e.at
FROM cs_case_event e
JOIN cs_case c ON c.id = e.case_id;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'cs_reporting') THEN
        CREATE ROLE cs_reporting NOLOGIN;
    END IF;
END $$;
DO $$
BEGIN
    EXECUTE format('GRANT USAGE ON SCHEMA %I TO cs_reporting', current_schema());
END $$;
GRANT SELECT ON v_case_summary, v_stage_activity, v_timer_due, v_case_events TO cs_reporting;
