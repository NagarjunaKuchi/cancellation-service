## NIRA Cancellation Services database (cancellation) - scripts inventory and deployment guide (PostgreSQL)

The service does not create or change tables itself (Hibernate only validates, `ddl-auto: validate`; there is no Flyway). A person deploys these scripts by hand with `psql`. The layout follows the `db_scripts` folders of id-authentication-nira (`mosip_ida`).

## Prerequisites
* PostgreSQL 15 or newer, and the access details of the DB server.
* `psql` installed on the deployment server.
* A DB super user (the reference uses `postgres`) for the deployment itself.
* Copy this `db_scripts/nira_cancellation` folder to the deployment server and run everything from inside it.

## Folder contents (`db_scripts/nira_cancellation`)
| File / folder | Purpose |
|---|---|
| `ddl/` | One file per object: `cancellation-<object>.sql` (tables, indexes, functions, trigger, views) with a header (purpose, history) |
| `dml/` | Seed data: `cancellation-cs_ref_data.csv` (reference data) and `cancellation-cs_workflow_config.sql` (workflow definition v1) |
| `ddl.sql` | Wrapper: runs the `ddl/` files in dependency order |
| `dml.sql` | Wrapper: loads the `dml/` files. No TRUNCATE: a second run fails instead of wiping data edited in the admin screens |
| `db.sql` | Creates the database `cancellation` and the schema `cancellation` if missing, sets the database `search_path` |
| `role_dbuser.sql` | Creates the application login (default `cancellationuser`) if missing |
| `role_reporting.sql` | Creates the read-only role `cs_reporting` (used by Superset) if missing |
| `grants.sql` | Application login: data access only (not the owner). `cs_reporting`: the `v_*` views only, never the tables (they hold NIN/AIN) |
| `drop_db.sql`, `drop_role.sql` | Destructive; used by `deploy.sh` only when `DROP_EXISTING=1` |
| `deploy.properties` | Settings for `deploy.sh` |
| `deploy.sh` | Runs the steps above in order |

The database name and the schema name are fixed: both are `cancellation`. They are written into the scripts and are not settings, so there is nothing to enter. Only the application login is a setting: `APP_USER` (default `cancellationuser`). All objects are created without a schema prefix and land in the `cancellation` schema.

## Properties (`deploy.properties`)
| Variable | Meaning |
|---|---|
| `DB_SERVERIP`, `DB_PORT` | The PostgreSQL server |
| `SU_USER`, `DEFAULT_DB_NAME` | Super user, and the database to connect to first (`postgres`) |
| `APP_USER` | Application login to create (the database and schema are fixed: `cancellation`) |
| `DML_FLAG` | `1` loads the seed data, `0` does not |
| `DROP_EXISTING` | `0` (default) never drops anything. `1` drops the database and the application role first: disposable environments only |
| `SU_USER_PWD`, `DBUSER_PWD` | Passwords. **Not in the file**: export them in the shell (an exported value wins over the file) |

## Deployment
```
cd db_scripts/nira_cancellation
export SU_USER_PWD='...'      # super user
export DBUSER_PWD='...'       # password for the application login
# edit deploy.properties (server, port, super user, application login)
bash deploy.sh deploy.properties
```
Then configure the service: `DB_URL=jdbc:postgresql://<server>:<port>/cancellation`, `DB_USER=<APP_USER>`, `DB_PASSWORD`, `DB_SCHEMA=cancellation` (the service default; Helm: `config.dbSchema`). `deploy.sh` prints these at the end.
Run on an empty server/database. On a second run the roles and database are left alone and the DDL fails on the first existing table: nothing is dropped or overwritten.

## Without deploy.sh
Run, as the super user and with `-v ON_ERROR_STOP=1 -v appuser=... -v su_user=...`: `role_dbuser.sql` (also `-v dbuserpwd=...`) and `role_reporting.sql` on the default database; `db.sql` on the default database; then on the new database `ddl.sql`, `grants.sql`, `dml.sql`.

## Post-deployment validation
```
psql -d cancellation -c "\dt cancellation.*"                          -- 8 tables + the monthly cs_case_event partitions
psql -d cancellation -c "select count(*) from cancellation.cs_ref_data"   -- 113
psql -d cancellation -c "select version, state from cancellation.cs_workflow_config"   -- 1, ACTIVE
```
Start the service: it validates the tables and refuses to run if they are missing or different.

## Changing the database later
There is no migration tool. A change to the structure or seed data is a new file (or a new numbered change script run by hand, with the entity change in the service) agreed with the DBA; record it in the object's header ("Modified Date / Comments"). Existing databases built earlier by Flyway already hold this structure: do not run these scripts on them.
