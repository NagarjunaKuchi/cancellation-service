-- -------------------------------------------------------------------------------------------------
-- Database Name: nira_cancellation
-- Object Name  : cs_ref_data
-- Purpose      : All master data: reasons, entities, org units, document requirements, notification templates, settings.
--
-- Created      : Dec-2026 (initial schema)
--
-- Modified Date        Comments / Remarks
-- ------------------------------------------------------------------------------------------
-- ------------------------------------------------------------------------------------------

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
