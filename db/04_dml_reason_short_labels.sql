-- 04_dml_reason_short_labels.sql: DML - short names for stop-listing reasons
-- Run once, in file order, as one transaction (see db/README.md). The next line fails if this script was already run.
INSERT INTO cs_db_script_log (script) VALUES ('04_dml_reason_short_labels.sql');

-- Short names for the stop-listing reasons, used in list screens (the UI mockups show "Defect", "Court Order", ...).
-- Working labels, not client-confirmed. The long BRD wording stays in "label" for forms.
UPDATE cs_ref_data r SET meta = r.meta || jsonb_build_object('shortLabel', v.s)
FROM (VALUES
  ('CARD_DEFECT', 'Defect'), ('CEASED_CITIZEN', 'Ceased Citizen'), ('COURT_ORDER', 'Court Order'),
  ('FRAUD', 'Fraud Registration'), ('INACCURATE_INFO', 'Inaccurate Information'),
  ('MULTIPLE_CITIZENSHIP_DOCS', 'Multiple Citizenship Documents'), ('MULTIPLE_REGISTRATION', 'Multiple Registration'),
  ('OTHER', 'Other'), ('REFUGEE_STATUS', 'Refugee Status'), ('TERRORISM_ALERT', 'Terrorism Alert')
) AS v(c, s)
WHERE r.type = 'STOPLIST_REASON' AND r.code = v.c;
