# 09 Test execution report

> Generated 2026-12-15 by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `6d20d8a`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.

## 1. Final quantitative assessment
| Item | Value |
|---|---|
| Modules analysed | 11 main packages, 4 controllers, 3 Flyway migrations, workflow seed, compose stack |
| APIs identified | 18 controller endpoints + 2 actuator route groups (20 rows in 03) |
| Business workflows identified | 11 (W1-W11 in 04); 25 workflow actions, 16 statuses, 7 stages, 11 queues, 7 roles |
| Scenarios identified | 123 automated + 15 not automated = 138 |
| Test cases documented | 123 automated test methods (06) + 15 manual/not-automated entries |
| Test cases automated | 123 methods = 148 executions with parameterisation |
| Test cases executed | 148 executions of 123 methods (all methods executed at least once) |
| Passed | 145 |
| Failed | 3 - all 3 are the known-defect tests that assert the correct behaviour (DB-09, DOC-11, INT-20); unexpected failures: 0 |
| Blocked / skipped | 0 skipped executions; 15 scenarios could not be automated or run (stubs, no UI test, no TLS, ...) |
| Missing functionality / testability gaps | see 11 (G-01..G-14) |
| Critical risks | none rated critical; 3 confirmed defects (medium) and 13 risks/observations in 10 |
| Remaining manual testing | UI in a browser, real integrations, TLS/ingress, multi-instance, load, Windows launchers, upgrade/migration, backup/restore |

Counts are computed from the surefire XML of the runs below, not typed by hand. A passing run means the assertions in the test passed against the sandbox; it is not a statement that the product is production ready.

## 2. Environment
Linux sandbox, Docker 29.x, OpenJDK 21, Maven 3.9.11; compose services postgres 16, keycloak 26.0, service (built locally from `cancellation-service` HEAD `6d20d8a`), ui (nginx), superset. Service published on 127.0.0.1:18080, Postgres on 127.0.0.1:5433 through `e2e/docker-compose.e2e.yml`; timers every 10 s. Database was not empty before the first run (3 pre-existing cases, still present after the final run: the cleanup only removes `E2E%` data).

## 3. Runs (profiles)
| Profile | Command | Methods | Executions | Passed | Failed | Skipped |
|---|---|---|---|---|---|---|
| default | `mvn test` | 114 | 139 | 139 | 0 | 0 |
| defect | `mvn test -De2e.groups=defect -De2e.excludedGroups=none` | 3 | 3 | 0 | 3 | 0 |
| perf | `... -De2e.groups=perf ...` | 3 | 3 | 3 | 0 | 0 |
| fault | `... -De2e.groups=fault ...` (stops and restarts postgres/keycloak containers) | 3 | 3 | 3 | 0 | 0 |
| **total** |  | 123 | 148 | 145 | 3 | 0 |

The default run took about 2 minutes (the async class alone about 70 s because it waits for the 10 s timer cycle). Runs were made repeatedly while developing; the numbers above are from the **final** run of each profile, made after the last change to the test code.

## 4. Per class (final run of each profile)
| Profile | Class | Executions | Passed | Failed | Skipped | Seconds |
|---|---|---|---|---|---|---|
| default | AdminE2E | 9 | 9 | 0 | 0 | 2.26 |
| default | AsyncE2E | 7 | 7 | 0 | 0 | 72.383 |
| default | DbIntegrityE2E | 8 | 8 | 0 | 0 | 0.709 |
| default | DocumentE2E | 10 | 10 | 0 | 0 | 1.161 |
| default | IntakeE2E | 22 | 22 | 0 | 0 | 14.241 |
| default | QueryE2E | 10 | 10 | 0 | 0 | 1.979 |
| default | ReportsE2E | 3 | 3 | 0 | 0 | 0.084 |
| default | SecurityE2E | 39 | 39 | 0 | 0 | 2.166 |
| default | WorkflowPathsE2E | 31 | 31 | 0 | 0 | 11.495 |
| defect | DbIntegrityE2E | 1 | 0 | 1 | 0 | 0.677 |
| defect | DocumentE2E | 1 | 0 | 1 | 0 | 0.354 |
| defect | IntakeE2E | 1 | 0 | 1 | 0 | 4.68 |
| perf | PerfSmokeE2E | 3 | 3 | 0 | 0 | 12.537 |
| fault | ResilienceE2E | 3 | 3 | 0 | 0 | 32.061 |

## 5. Per module
| Module | Methods | Executions | Passed | Failed |
|---|---|---|---|---|
| Administration | 9 | 9 | 9 | 0 |
| Case intake | 20 | 23 | 22 | 1 |
| Database integrity | 9 | 9 | 8 | 1 |
| Documents | 11 | 11 | 10 | 1 |
| Performance smoke | 3 | 3 | 3 | 0 |
| Reports | 3 | 3 | 3 | 0 |
| Resilience | 3 | 3 | 3 | 0 |
| Search and queues | 10 | 10 | 10 | 0 |
| Security | 18 | 39 | 39 | 0 |
| Timers and outbox | 7 | 7 | 7 | 0 |
| Workflow actions | 30 | 31 | 31 | 0 |
Priority mix of the 123 methods: P0: 44, P1: 59, P2: 18, P3: 2.

## 6. Failures
| Test | What it asserts | Observed | Defect |
|---|---|---|---|
| E2E-DB-09 | KNOWN DEFECT: no NIN/AIN value may appear in the service log (Hibernate JDBC error logger prints the unique-key detail) | assertion failed (current behaviour is wrong) | D-03 |
| E2E-DOC-11 | KNOWN DEFECT: a document uploaded by user A can be attached to a case by user B (uploader not checked) | assertion failed (current behaviour is wrong) | D-02 |
| E2E-INT-20 | submit with more than the configured number of files (UPLOAD_MAX_FILES=10) must be rejected | assertion failed (current behaviour is wrong) | D-01 |
These three tests encode the **correct** behaviour and fail because of confirmed service defects. They are tagged `defect` and excluded from the default run so the default run stays a regression signal; they should be moved back into the default profile when the defects are fixed.

## 7. Observations printed by tests (recorded, not judged)
- `OBSERVATION E2E-ADM-04b: validate(queues=[]) errors=[] warnings=[Intake: notification event STOP_LIST_SUBMITTED has no template, so no message will be sent, Action CANCEL_ALIEN: marked derived (working decision, not in BRD 8.2) -`
- `OBSERVATION E2E-DOC-08: other legal officer reading an attached document -> HTTP 200`
- `OBSERVATION E2E-FLT-01: during DB outage /actuator/health=-1 /actuator/health/readiness=200`
- `OBSERVATION E2E-FLT-02: /me with a previously issued token while Keycloak is down -> HTTP 200`
- `OBSERVATION E2E-Q-04: GET /cases/garbage%20id (percent sign re-encoded by the client) -> HTTP 401`
- `OBSERVATION E2E-REP-02: admin -> HTTP 404 NOT_FOUND`
- `OBSERVATION E2E-REP-02: auditor -> HTTP 404 NOT_FOUND`
- `OBSERVATION E2E-REP-02: director -> HTTP 404 NOT_FOUND`
- `OBSERVATION E2E-REP-02: supervisor -> HTTP 404 NOT_FOUND`
- `OBSERVATION E2E-WF-15: supervisor acting on another officer's case -> HTTP 403`
- `OBSERVATION E2E-WF-28: a CANCELLED NIN cannot be stop-listed again until the case reaches CLEARED/REVERSAL_APPROVED`
- `PERF E2E-PERF-02 n=20 p95=762ms max=792ms`
- `PERF E2E-PERF-01 n=40 p50=319ms p95=383ms max=384ms`
Performance numbers come from one run on a laptop-class sandbox with one service instance and prove nothing about capacity.

## 8. Existing tests (run for baseline, unchanged)
| Class | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| WorkflowIT | 13 | 0 | 0 | 0 |
| ApiSecurityIT | 5 | 0 | 0 | 0 |
| WorkflowValidatorTest | 7 | 0 | 0 | 0 |
Run with `CS_TEST_DB_URL/USER/PASSWORD` pointing at the sandbox Postgres and `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC`. Each run creates its own schema (`it_...`, `sec_...`); two leftover schemas from this run were dropped by hand.

## 9. Problems met while building the suite (all in the test code or setup, none changed production code)
JDBC time-zone rejected by postgres:16 (`Asia/Calcutta`) -> test JVM pinned to UTC; `cs_case_event` is append-only so cleanup cannot delete events; reference-data type names cannot contain digits (`E2E_TYPE` was refused, `E_TYPE_TEST` used); surefire's default include pattern ignores `*E2E` class names (explicit include added); Keycloak occasionally answered 401 to a burst of password logins (token fetch is now serialised with 3 attempts); a test I wrote assumed `queues=[]` is rejected by the validator (it is not, see R-03) and had created a stray DRAFT workflow version, which was deleted by hand from the sandbox DB.

## 10. Not executed
See 05 section 3 and 11. In particular: no browser/UI test, no TLS, no real integration, no outbox failure path, no multi-instance run, no load test.
