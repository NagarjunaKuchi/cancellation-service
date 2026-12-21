-- 05_dml_country_codes.sql: DML - dial codes
-- Run once, in file order, as one transaction (see db/README.md). The next line fails if this script was already run.
INSERT INTO cs_db_script_log (script) VALUES ('05_dml_country_codes.sql');

-- Dial codes for the contact section of the stop-listing form. Dummy master data, not client-confirmed.
INSERT INTO cs_ref_data (type, code, label, active, sort_order, meta, updated_at, updated_by) VALUES
  ('COUNTRY_CODE', '+256', '+256 Uganda', true, 1, '{}', now(), NULL),
  ('COUNTRY_CODE', '+254', '+254 Kenya', true, 2, '{}', now(), NULL),
  ('COUNTRY_CODE', '+255', '+255 Tanzania', true, 3, '{}', now(), NULL),
  ('COUNTRY_CODE', '+250', '+250 Rwanda', true, 4, '{}', now(), NULL),
  ('COUNTRY_CODE', '+257', '+257 Burundi', true, 5, '{}', now(), NULL),
  ('COUNTRY_CODE', '+211', '+211 South Sudan', true, 6, '{}', now(), NULL),
  ('COUNTRY_CODE', '+243', '+243 DR Congo', true, 7, '{}', now(), NULL),
  ('COUNTRY_CODE', '+91', '+91 India', true, 8, '{}', now(), NULL),
  ('COUNTRY_CODE', '+44', '+44 United Kingdom', true, 9, '{}', now(), NULL),
  ('COUNTRY_CODE', '+1', '+1 United States / Canada', true, 10, '{}', now(), NULL);
