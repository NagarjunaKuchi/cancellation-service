-- -------------------------------------------------------------------------------------------------
-- Database Name: nira_cancellation
-- Object Name  : cs_document
-- Purpose      : Document metadata only; content is in the object store.
--
-- Created      : Dec-2026 (initial schema)
--
-- Modified Date        Comments / Remarks
-- ------------------------------------------------------------------------------------------
-- ------------------------------------------------------------------------------------------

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
