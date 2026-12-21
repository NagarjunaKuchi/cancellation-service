-- Deploys every DDL script, in dependency order. Connect to the cancellation database first (schema cancellation).
SET search_path TO cancellation;

\ir ddl/cancellation-cs_ref_data.sql
\ir ddl/cancellation-cs_application_seq.sql
\ir ddl/cancellation-cs_workflow_config.sql
\ir ddl/cancellation-cs_case.sql
\ir ddl/cancellation-cs_stage_record.sql
\ir ddl/cancellation-cs_case_event.sql
\ir ddl/cancellation-cs_document.sql
\ir ddl/cancellation-cs_assignment_cursor.sql
\ir ddl/cancellation-cs_outbox.sql
\ir ddl/cancellation-reporting_views.sql
