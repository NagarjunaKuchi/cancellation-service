-- -------------------------------------------------------------------------------------------------
-- Database Name: nira_cancellation
-- Object Name  : views v_case_summary, v_stage_activity, v_timer_due, v_case_events, v_rpt_*
-- Purpose      : Read-only views for Superset. The v_rpt_* views carry no NIN/AIN and no application id: counts and breakdowns only.
--
-- Created      : Dec-2026 (initial schema)
--
-- Modified Date        Comments / Remarks
-- ------------------------------------------------------------------------------------------
-- ------------------------------------------------------------------------------------------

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

-- Statistics views for the dashboards. They carry NO NIN/AIN and no application id: counts and breakdowns only.
CREATE VIEW v_rpt_submissions AS
SELECT c.created_at::date                          AS submitted_on,
       date_trunc('month', c.created_at)::date     AS submitted_month,
       c.id_type,
       c.reason_code,
       coalesce(r.meta ->> 'shortLabel', r.label, c.reason_code) AS reason,
       c.requesting_entity,
       coalesce(c.reporter_name, c.reporter_id)    AS submitted_by,
       c.status,
       (c.closed_at IS NOT NULL)                   AS is_closed,
       c.assigned_to_role,
       c.attrs ->> 'district'                      AS district,
       date_part('day', coalesce(c.closed_at, now()) - c.created_at)::int AS age_days
FROM cs_case c
LEFT JOIN cs_ref_data r ON r.type = 'STOPLIST_REASON' AND r.code = c.reason_code;

CREATE VIEW v_rpt_stages AS
SELECT s.stage_code,
       s.state,
       s.outcome,
       s.opened_at::date                           AS opened_on,
       s.closed_at::date                           AS closed_on,
       s.extended_count,
       CASE WHEN s.closed_at IS NOT NULL
            THEN round(extract(epoch FROM (s.closed_at - s.opened_at)) / 86400.0, 2) END AS duration_days
FROM cs_stage_record s;

GRANT SELECT ON v_rpt_submissions, v_rpt_stages TO cs_reporting;
