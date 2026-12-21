-- -------------------------------------------------------------------------------------------------
-- Database Name: nira_cancellation
-- Object Name  : sequence cs_application_seq, function cs_next_application_id()
-- Purpose      : Application id generator: prefix from cs_ref_data (SETTING / APPLICATION_ID_PREFIX), year, 9-digit counter.
--
-- Created      : Dec-2026 (initial schema)
--
-- Modified Date        Comments / Remarks
-- ------------------------------------------------------------------------------------------
-- ------------------------------------------------------------------------------------------

-- NIRA Cancellation Services - core schema
-- Design: current state (cs_case) + generic stage records + append-only event log.
-- Workflow rules, reasons, templates and timers are DATA (cs_workflow_config, cs_ref_data).

CREATE SEQUENCE cs_application_seq START 1;

CREATE FUNCTION cs_next_application_id() RETURNS varchar LANGUAGE plpgsql AS $$
DECLARE v_prefix text;
BEGIN
    SELECT coalesce((SELECT label FROM cs_ref_data WHERE type = 'SETTING' AND code = 'APPLICATION_ID_PREFIX'), 'CSP') INTO v_prefix;
    RETURN v_prefix || '-' || to_char(now(), 'YYYY') || '-' || lpad(nextval('cs_application_seq')::text, 9, '0');
END $$;
