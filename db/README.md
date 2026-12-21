# Database scripts

The service no longer creates or changes tables itself (Flyway is removed; Hibernate only validates, `ddl-auto: validate`). A person runs these scripts by hand, in file order, on an empty schema. The service refuses to start if the tables do not match.

| Script | Kind | Content |
|---|---|---|
| `00_ddl_script_log.sql` | DDL | table `cs_db_script_log`: which scripts have been run |
| `01_ddl_schema.sql` | DDL | sequence, tables, constraints, indexes, append-only trigger, `cs_reporting` role |
| `02_dml_reference_data.sql` | DML | reference data: reasons, notification templates, flags |
| `03_dml_workflow_seed.sql` | DML | workflow definition v1, state ACTIVE |
| `04_dml_reason_short_labels.sql` | DML | short reason names for list screens |
| `05_dml_country_codes.sql` | DML | dial codes (dummy data) |
| `06_ddl_reporting_views.sql` | DDL | `v_*` views for Superset |
| `07_ddl_created_by_name.sql` | DDL | column `cs_case.created_by_name` |

## Running them
Pick the schema first (`public` or a dedicated one such as `cancellation`) and use the same name as `DB_SCHEMA` in the service. The database user needs `CREATE` on the database (to make the schema) and, for `01`, `CREATEROLE` (it creates the `cs_reporting` role if missing).

```
cd db/tools
PGHOST=... PGPORT=5432 PGDATABASE=cancellation PGUSER=... PGPASSWORD=... ./run.sh cancellation     # Linux/macOS
.\run.ps1 -Schema cancellation                                                                       # Windows (same PG* variables)
```
Without the helper, with any SQL client: set the default schema / search_path, then run each file in order, each in one transaction. With psql: `PGOPTIONS="-c search_path=cancellation" psql -v ON_ERROR_STOP=1 -1 -f 01_ddl_schema.sql`.

Rules:
- Every script after `00` starts by inserting its own name into `cs_db_script_log`. Running one twice fails at once and, in a single transaction, changes nothing.
- Never run `02`-`05` again to "refresh" data: later edits made through the admin screens would clash. Change data with a new script.
- A change to the structure or seed data is a new numbered script (`08_...sql`) plus the matching entity change; never edit a script that has been run anywhere.
- A database built earlier by Flyway already contains everything up to `07`; do not run these on it. (It also has an unused `flyway_schema_history` table, which can stay or be dropped.) To use the log table there, run `00` and insert the names of `01`..`07` by hand.
- The scripts do not drop anything. To start over on a disposable database, drop the schema yourself.
