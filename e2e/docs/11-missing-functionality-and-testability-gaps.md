# 11 Missing functionality and testability gaps

> Generated 2026-12-21 by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `8291ecf`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.

| ID | Kind | Gap | Suggestion |
|---|---|---|---|
| G-01 | Testability | No failure-injection point in the stub integrations (identity, lifecycle, notifier), so outbox retry/DEAD and `ID_NOT_FOUND`/`DOB_MISMATCH` cannot be tested end to end | Make the stub mode configurable (fail N times / unknown ids) |
| G-02 | Testability | Timers can only be triggered by editing `due_at` in the database and waiting for the cron; the service clock is not controllable from outside | Test-only endpoint or profile with a settable clock (must never exist in production) |
| G-03 | Testability | No API to delete test data; `cs_case_event` is append-only, so cleanup leaves orphan events and the suite must use direct SQL | Dedicated schema/database per run, or a test tenant marker |
| G-04 | Testability | The UI proxy forwards only `/api/`; actuator tests need the service port published (overlay does this) | Keep the overlay out of production compose |
| G-05 | Testability | The shipped Keycloak realm has no public client with direct grants; the suite adds `cancellation-e2e` with `scripts/setup-e2e.sh` | Provide a test realm export |
| G-06 | Testability | No OpenAPI/Swagger document in the repository (a Postman/OpenAPI file was offered earlier, not produced) | Generate the contract and use it for schema assertions |
| G-07 | Missing functionality | No API to list, inspect or re-drive DEAD outbox rows | See R-04 |
| G-08 | Missing functionality | Nothing triggers `REREG_APPROVED` / `REREG_REJECTED`; cases can stay in `RE_REGISTRATION_PENDING` forever | Define the integration or an admin action |
| G-09 | Missing functionality | No API to delete or replace an uploaded document (state DELETED is only filtered on read) | Confirm requirement |
| G-10 | Missing functionality | No pagination on search (hard limit 50) | Confirm requirement |
| G-11 | Missing functionality | Cancelled / auto-cancelled / reversal-rejected cases are never closed | See R-01 |
| G-12 | Coverage | No browser UI E2E; Angular UI untested | Playwright |
| G-13 | Coverage | Single service instance only; SKIP LOCKED and advisory-lock behaviour with two instances not exercised | `--scale service=2` run |
| G-14 | Coverage | Superset dashboards, TLS, load, upgrade/migration and Windows launchers not covered | See 05 section 3 |
