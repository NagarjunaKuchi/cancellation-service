-- 06_ddl_reporting_views.sql: DDL - reporting views
-- Run once, in file order, as one transaction (see db/README.md). The next line fails if this script was already run.
INSERT INTO cs_db_script_log (script) VALUES ('06_ddl_reporting_views.sql');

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
