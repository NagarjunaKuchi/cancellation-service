-- -------------------------------------------------------------------------------------------------
-- Database Name: nira_cancellation
-- Object Name  : cs_outbox
-- Purpose      : Transactional outbox: notifications and ID-system calls.
--
-- Created      : Dec-2026 (initial schema)
--
-- Modified Date        Comments / Remarks
-- ------------------------------------------------------------------------------------------
-- ------------------------------------------------------------------------------------------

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
