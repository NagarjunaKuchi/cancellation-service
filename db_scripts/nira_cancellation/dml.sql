-- Loads the seed data, once, into the empty tables. No TRUNCATE: running it twice fails on the keys instead of wiping data
-- changed through the admin screens. Connect to the application database first; psql variable: schema. Run from this folder.
SET search_path TO :"schema";

\ir dml/cancellation-cs_workflow_config.sql

\COPY cs_ref_data (type,code,label,active,sort_order,meta,updated_at,updated_by) FROM './dml/cancellation-cs_ref_data.csv' delimiter ',' HEADER csv;
