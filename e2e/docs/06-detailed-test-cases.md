# 06 Detailed test cases

> Generated 2026-12-21 by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `8291ecf`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.

129 automated test methods (154 executions with parameterisation) plus 15 identified-but-not-automated scenarios (end of file). Priority scale: P0 = must never regress (data loss, security, core flow), P1 = important behaviour, P2 = edge or secondary, P3 = cosmetic or low risk. "Execution steps" point to the Java method, which is the authoritative, executable step list; steps are not duplicated in prose to avoid drift.

The same data is in `NIRA_Cancellation_E2E_Test_Catalog.xlsx` (sheet *Test cases*).

### E2E-ADM-01 - admin-only endpoints refuse every other role and anonymous callers
| Field | Value |
|---|---|
| Module | Administration |
| Feature | admin-only endpoints refuse every other role and anonymous callers |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; side effect: publishing adds a workflow version |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AdminE2E#adminOnly` (1 execution(s)). Summary: admin-only endpoints refuse every other role and anonymous callers |
| API / component | admin endpoints |
| Expected HTTP status / response | 403 for six non-admin roles, 401 anonymous |
| Expected DB state | no change |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ADM-02 - versions list: exactly one ACTIVE version, newest first
| Field | Value |
|---|---|
| Module | Administration |
| Feature | versions list |
| Test type | Functional, Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; side effect: publishing adds a workflow version |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AdminE2E#versions` (1 execution(s)). Summary: versions list: exactly one ACTIVE version, newest first |
| API / component | GET /admin/workflow/versions |
| Expected HTTP status / response | 200; exactly one ACTIVE; newest first |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ADM-03 - validate accepts the active definition and reports errors for broken ones, without persisting anything
| Field | Value |
|---|---|
| Module | Administration |
| Feature | validate accepts the active definition and reports errors for broken ones, without persist |
| Test type | Functional, API |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; side effect: publishing adds a workflow version |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AdminE2E#validate` (1 execution(s)). Summary: validate accepts the active definition and reports errors for broken ones, without persisting anything |
| API / component | POST /admin/workflow/validate |
| Expected HTTP status / response | 200 with no errors for the active definition; errors for empty/broken ones |
| Expected DB state | nothing persisted |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ADM-04 - saving an invalid draft is refused with INVALID_WORKFLOW and creates no version
| Field | Value |
|---|---|
| Module | Administration |
| Feature | saving an invalid draft is refused with INVALID_WORKFLOW and creates no version |
| Test type | Negative, Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; side effect: publishing adds a workflow version |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AdminE2E#invalidDraft` (1 execution(s)). Summary: saving an invalid draft is refused with INVALID_WORKFLOW and creates no version |
| API / component | POST /admin/workflow/drafts |
| Expected HTTP status / response | 422 INVALID_WORKFLOW |
| Expected DB state | no version row created |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ADM-04b - OBSERVATION: a definition with no queues passes validation (nobody could then work any case)
| Field | Value |
|---|---|
| Module | Administration |
| Feature | OBSERVATION |
| Test type | Functional |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; side effect: publishing adds a workflow version |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AdminE2E#emptyQueuesAccepted` (1 execution(s)). Summary: OBSERVATION: a definition with no queues passes validation (nobody could then work any case) |
| API / component | POST /admin/workflow/validate |
| Expected HTTP status / response | 200 with NO error for a definition without queues (OBSERVATION / risk) |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ADM-05 - publish rules: unknown version 404, non-draft 409 NOT_A_DRAFT
| Field | Value |
|---|---|
| Module | Administration |
| Feature | publish rules |
| Test type | Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; side effect: publishing adds a workflow version |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AdminE2E#publishRules` (1 execution(s)). Summary: publish rules: unknown version 404, non-draft 409 NOT_A_DRAFT |
| API / component | POST /admin/workflow/{v}/publish, copy-to-draft |
| Expected HTTP status / response | 404 unknown; 409 NOT_A_DRAFT |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ADM-06 - publishing a copy: cases created earlier stay pinned to their version, new cases use the new one, both keep working
| Field | Value |
|---|---|
| Module | Administration |
| Feature | publishing a copy |
| Test type | Functional, Database |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; side effect: publishing adds a workflow version |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AdminE2E#publishPinning` (1 execution(s)). Summary: publishing a copy: cases created earlier stay pinned to their version, new cases use the new one, both keep working |
| API / component | POST /admin/workflow/{v}/copy-to-draft, /publish |
| Expected HTTP status / response | 200 |
| Expected DB state | new version ACTIVE, previous RETIRED, old cases keep their version and still progress; side effect: adds one workflow version |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ADM-07 - reference data upsert: create, read back, update, deactivate; validation of type, code and label
| Field | Value |
|---|---|
| Module | Administration |
| Feature | reference data upsert |
| Test type | Functional, Negative, Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; side effect: publishing adds a workflow version |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AdminE2E#refDataUpsert` (1 execution(s)). Summary: reference data upsert: create, read back, update, deactivate; validation of type, code and label |
| API / component | PUT /admin/ref-data/{type}/{code}, GET /ref-data/{type} |
| Expected HTTP status / response | 200/204 create, update, deactivate; 422 blank label / bad type; 400 bad JSON |
| Expected DB state | row created then updated; inactive hidden from list |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ADM-08 - ref-data list for an unknown type is empty, not an error
| Field | Value |
|---|---|
| Module | Administration |
| Feature | ref-data list for an unknown type is empty, not an error |
| Test type | Negative |
| Priority | P3 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; side effect: publishing adds a workflow version |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AdminE2E#unknownType` (1 execution(s)). Summary: ref-data list for an unknown type is empty, not an error |
| API / component | GET /ref-data/{type} |
| Expected HTTP status / response | 200 empty list for unknown type |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ASY-01 - notice timer expiry auto-cancels the case (AUTO_EXPIRY_180) and queues deactivation + notification
| Field | Value |
|---|---|
| Module | Timers and outbox |
| Feature | notice timer expiry auto-cancels the case (AUTO_EXPIRY_180) and queues deactivation + noti |
| Test type | Messaging / event-driven, Functional |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; timer cron every 10 s |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AsyncE2E#noticeExpiry` (1 execution(s)). Summary: notice timer expiry auto-cancels the case (AUTO_EXPIRY_180) and queues deactivation + notification |
| API / component | timer job (cs_stage_record.due_at moved to the past) |
| Expected HTTP status / response | case becomes AUTO_CANCELLED within 60 s |
| Expected DB state | NOTICE stage CLOSED |
| Expected events / side effects | event AUTO_EXPIRY_180 by system actor; outbox DEACTIVATE_ID + AUTO_CANCELLED |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ASY-02 - interview timer expiry issues the notice automatically (AUTO_EXPIRY_30) and reassigns to the case owner
| Field | Value |
|---|---|
| Module | Timers and outbox |
| Feature | interview timer expiry issues the notice automatically (AUTO_EXPIRY_30) and reassigns to t |
| Test type | Messaging / event-driven, Functional |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; timer cron every 10 s |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AsyncE2E#interviewExpiry` (1 execution(s)). Summary: interview timer expiry issues the notice automatically (AUTO_EXPIRY_30) and reassigns to the case owner |
| API / component | timer job |
| Expected HTTP status / response | case becomes NOTICE_ISSUED |
| Expected DB state | INTERVIEW closed, NOTICE open with due_at, assignee is a legal officer |
| Expected events / side effects | event AUTO_EXPIRY_30 |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ASY-03 - timers that are not due, or whose stage is already closed, do not fire
| Field | Value |
|---|---|
| Module | Timers and outbox |
| Feature | timers that are not due, or whose stage is already closed, do not fire |
| Test type | Messaging / event-driven, Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; timer cron every 10 s |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AsyncE2E#notDueDoesNotFire` (1 execution(s)). Summary: timers that are not due, or whose stage is already closed, do not fire |
| API / component | timer job |
| Expected HTTP status / response | not-due and closed-stage timers do not fire in 25 s |
| Expected DB state | status and event count unchanged |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ASY-04 - timer action is not repeated: exactly one AUTO_EXPIRY_180 event per case
| Field | Value |
|---|---|
| Module | Timers and outbox |
| Feature | timer action is not repeated |
| Test type | Messaging / event-driven, Performance / reliability |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; timer cron every 10 s |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AsyncE2E#firesOnce` (1 execution(s)). Summary: timer action is not repeated: exactly one AUTO_EXPIRY_180 event per case |
| API / component | timer job |
| Expected HTTP status / response | fires exactly once |
| Expected DB state | one AUTO_EXPIRY_180 event after 22 s more |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ASY-05 - outbox rows reach SENT with attempts >= 1, unique dedupe keys, kinds HOOK/NOTIFY, no row stuck PENDING
| Field | Value |
|---|---|
| Module | Timers and outbox |
| Feature | outbox rows reach SENT with attempts >= 1, unique dedupe keys, kinds HOOK/NOTIFY, no row s |
| Test type | Messaging / event-driven |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; timer cron every 10 s |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AsyncE2E#outboxDelivery` (1 execution(s)). Summary: outbox rows reach SENT with attempts >= 1, unique dedupe keys, kinds HOOK/NOTIFY, no row stuck PENDING |
| API / component | outbox poller |
| Expected HTTP status / response | all rows SENT |
| Expected DB state | attempts recorded, sent_at set, kind HOOK/NOTIFY, last_error null, unique dedupe_key |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ASY-06 - duplicate dedupe_key is rejected by the database (at-most-once enqueue)
| Field | Value |
|---|---|
| Module | Timers and outbox |
| Feature | duplicate dedupe_key is rejected by the database (at-most-once enqueue) |
| Test type | Messaging / event-driven, Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; timer cron every 10 s |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AsyncE2E#outboxDedupeConstraint` (1 execution(s)). Summary: duplicate dedupe_key is rejected by the database (at-most-once enqueue) |
| API / component | database |
| Expected HTTP status / response | duplicate dedupe_key rejected |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-ASY-07 - outbox state machine: only PENDING/SENT/FAILED/DEAD allowed
| Field | Value |
|---|---|
| Module | Timers and outbox |
| Feature | outbox state machine |
| Test type | Messaging / event-driven, Database |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; timer cron every 10 s |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `AsyncE2E#outboxStateCheck` (1 execution(s)). Summary: outbox state machine: only PENDING/SENT/FAILED/DEAD allowed |
| API / component | database |
| Expected HTTP status / response | invalid state rejected by cs_outbox_state_check |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DB-01 - the schema was built by the db_scripts (no Flyway): database and schema cancellation, 8 tables, reference data and workflow v1 seeded
| Field | Value |
|---|---|
| Module | Database integrity |
| Feature | the schema was built by the db_scripts (no Flyway) |
| Test type | Database, Configuration / deployment |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DbIntegrityE2E#scriptBuiltSchema` (1 execution(s)). Summary: the schema was built by the db_scripts (no Flyway): database and schema cancellation, 8 tables, reference data and workflow v1 seeded |
| API / component | database |
| Expected HTTP status / response | - |
| Expected DB state | database and schema `cancellation`; no Flyway table, nothing in public; 8 tables, 6 reporting views, >= 113 reference rows, workflow v1 present |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DB-02 - only one open case per identifier: unique partial index rejects a second open row
| Field | Value |
|---|---|
| Module | Database integrity |
| Feature | only one open case per identifier |
| Test type | Database |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DbIntegrityE2E#uniqueOpen` (1 execution(s)). Summary: only one open case per identifier: unique partial index rejects a second open row |
| API / component | database |
| Expected HTTP status / response | second open row for the same identifier rejected (uq_cs_case_open_id) |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DB-03 - idempotency key is unique across cases
| Field | Value |
|---|---|
| Module | Database integrity |
| Feature | idempotency key is unique across cases |
| Test type | Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DbIntegrityE2E#uniqueIdempotency` (1 execution(s)). Summary: idempotency key is unique across cases |
| API / component | database |
| Expected HTTP status / response | idempotency-key unique index present, one row per key |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DB-04 - event table is partitioned and future partitions exist (timer job maintains 12 months ahead)
| Field | Value |
|---|---|
| Module | Database integrity |
| Feature | event table is partitioned and future partitions exist (timer job maintains 12 months ahea |
| Test type | Database, Configuration / deployment |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DbIntegrityE2E#partitions` (1 execution(s)). Summary: event table is partitioned and future partitions exist (timer job maintains 12 months ahead) |
| API / component | database |
| Expected HTTP status / response | cs_case_event partitions: at least 12, incl. 6 months ahead |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DB-05 - foreign keys: stage records and documents cannot point at a missing case; events and outbox have no FK (known design gap)
| Field | Value |
|---|---|
| Module | Database integrity |
| Feature | foreign keys |
| Test type | Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DbIntegrityE2E#foreignKeys` (1 execution(s)). Summary: foreign keys: stage records and documents cannot point at a missing case; events and outbox have no FK (known design gap) |
| API / component | database |
| Expected HTTP status / response | FKs stage_record/document -> case exist; none on outbox/events (documented gap); orphan stage rejected |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DB-06 - application ids follow CSP-yyyy-nnnnnnnnn and are unique across all cases
| Field | Value |
|---|---|
| Module | Database integrity |
| Feature | application ids follow CSP-yyyy-nnnnnnnnn and are unique across all cases |
| Test type | Database |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DbIntegrityE2E#applicationIdFormat` (1 execution(s)). Summary: application ids follow CSP-yyyy-nnnnnnnnn and are unique across all cases |
| API / component | database |
| Expected HTTP status / response | application ids match CSP-yyyy-nnnnnnnnn and are unique |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DB-07 - optimistic-lock version on a case only ever increases, and equals the number of applied actions
| Field | Value |
|---|---|
| Module | Database integrity |
| Feature | optimistic-lock version on a case only ever increases, and equals the number of applied ac |
| Test type | Database |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DbIntegrityE2E#versionConsistency` (1 execution(s)). Summary: optimistic-lock version on a case only ever increases, and equals the number of applied actions |
| API / component | database |
| Expected HTTP status / response | case version = number of applied actions |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DB-08 - closed_at is set iff the status is terminal in the workflow (CLEARED, REVERSAL_APPROVED)
| Field | Value |
|---|---|
| Module | Database integrity |
| Feature | closed_at is set iff the status is terminal in the workflow (CLEARED, REVERSAL_APPROVED) |
| Test type | Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DbIntegrityE2E#closedAtConsistency` (1 execution(s)). Summary: closed_at is set iff the status is terminal in the workflow (CLEARED, REVERSAL_APPROVED) |
| API / component | database |
| Expected HTTP status / response | closed_at set iff status is CLEARED or REVERSAL_APPROVED |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DB-09 - KNOWN DEFECT: no NIN/AIN value may appear in the service log (Hibernate JDBC error logger prints the unique-key detail)
| Field | Value |
|---|---|
| Module | Database integrity |
| Feature | KNOWN DEFECT |
| Test type | Security, Database |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DbIntegrityE2E#noIdsInLogs` (1 execution(s)). Summary: KNOWN DEFECT: no NIN/AIN value may appear in the service log (Hibernate JDBC error logger prints the unique-key detail) |
| API / component | service log |
| Expected HTTP status / response | expected: no NIN/AIN in the log (KNOWN DEFECT: Hibernate logs the unique-key detail) |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - known-defect profile (expected to fail until fixed) |
| Last result | **FAIL (known defect)** (1 execution(s)) |

### E2E-DOC-01 - valid pdf, png and jpg are accepted and stored as STAGED with size, type and SHA-256
| Field | Value |
|---|---|
| Module | Documents |
| Feature | valid pdf, png and jpg are accepted and stored as STAGED with size, type and SHA-256 |
| Test type | Positive, Database |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DocumentE2E#validTypes` (1 execution(s)). Summary: valid pdf, png and jpg are accepted and stored as STAGED with size, type and SHA-256 |
| API / component | POST /documents |
| Expected HTTP status / response | 200 with size |
| Expected DB state | STAGED row: size, type, uploader, SHA-256 matches |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DOC-02 - content round-trip: downloaded bytes equal uploaded bytes
| Field | Value |
|---|---|
| Module | Documents |
| Feature | content round-trip |
| Test type | Positive, API |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DocumentE2E#roundTrip` (1 execution(s)). Summary: content round-trip: downloaded bytes equal uploaded bytes |
| API / component | POST /documents, GET /documents/{id}/content |
| Expected HTTP status / response | 200, bytes identical, Content-Disposition, nosniff |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DOC-03 - rejected: disallowed extension, content not matching the extension, empty file, unreadable (<4 bytes)
| Field | Value |
|---|---|
| Module | Documents |
| Feature | rejected |
| Test type | Negative |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DocumentE2E#rejectedFiles` (1 execution(s)). Summary: rejected: disallowed extension, content not matching the extension, empty file, unreadable (<4 bytes) |
| API / component | POST /documents |
| Expected HTTP status / response | 422 (FILE_TYPE for spoofed content) |
| Expected DB state | no document row |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DOC-04 - size boundary: exactly 10 MB accepted, 10 MB + 1 byte refused with FILE_TOO_LARGE
| Field | Value |
|---|---|
| Module | Documents |
| Feature | size boundary |
| Test type | Boundary |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DocumentE2E#sizeBoundary` (1 execution(s)). Summary: size boundary: exactly 10 MB accepted, 10 MB + 1 byte refused with FILE_TOO_LARGE |
| API / component | POST /documents |
| Expected HTTP status / response | 200 at exactly 10 MB; 422 FILE_TOO_LARGE at +1 byte |
| Expected DB state | row for the 10 MB file |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DOC-05 - unknown or missing document category, missing file part
| Field | Value |
|---|---|
| Module | Documents |
| Feature | unknown or missing document category, missing file part |
| Test type | Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DocumentE2E#badRequests` (1 execution(s)). Summary: unknown or missing document category, missing file part |
| API / component | POST /documents |
| Expected HTTP status / response | 422 unknown category; 400 missing part |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DOC-06 - stored file name is sanitised: path separators cannot survive
| Field | Value |
|---|---|
| Module | Documents |
| Feature | stored file name is sanitised |
| Test type | Security, Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DocumentE2E#fileNameSanitised` (1 execution(s)). Summary: stored file name is sanitised: path separators cannot survive |
| API / component | POST /documents |
| Expected HTTP status / response | 200 |
| Expected DB state | stored file_name and object_key contain no separators / .. |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DOC-07 - a staged (unattached) document can be downloaded only by its uploader
| Field | Value |
|---|---|
| Module | Documents |
| Feature | a staged (unattached) document can be downloaded only by its uploader |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DocumentE2E#stagedAccess` (1 execution(s)). Summary: a staged (unattached) document can be downloaded only by its uploader |
| API / component | GET /documents/{id}/content |
| Expected HTTP status / response | 200 uploader; 404 others; 401 anonymous |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DOC-08 - an attached document follows case visibility: assignee, reporter and oversight roles read it, unrelated roles get 404
| Field | Value |
|---|---|
| Module | Documents |
| Feature | an attached document follows case visibility |
| Test type | Security, Functional |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DocumentE2E#attachedAccess` (1 execution(s)). Summary: an attached document follows case visibility: assignee, reporter and oversight roles read it, unrelated roles get 404 |
| API / component | GET /documents/{id}/content |
| Expected HTTP status / response | 200 reporter, assignee, oversight roles; other legal officer 200 (observation); district officer 200/404 |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DOC-09 - unknown and malformed document ids: 404 / 400
| Field | Value |
|---|---|
| Module | Documents |
| Feature | unknown and malformed document ids |
| Test type | Negative |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DocumentE2E#unknownIds` (1 execution(s)). Summary: unknown and malformed document ids: 404 / 400 |
| API / component | GET /documents/{id}/content |
| Expected HTTP status / response | 404 unknown, 400 malformed |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DOC-10 - action documents: wrong-category document does not satisfy a mandatory requirement
| Field | Value |
|---|---|
| Module | Documents |
| Feature | action documents |
| Test type | Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DocumentE2E#wrongCategoryDoesNotCount` (1 execution(s)). Summary: action documents: wrong-category document does not satisfy a mandatory requirement |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 422 DOCUMENTS_REQUIRED |
| Expected DB state | wrong-category document stays STAGED |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-DOC-11 - KNOWN DEFECT: a document uploaded by user A can be attached to a case by user B (uploader not checked)
| Field | Value |
|---|---|
| Module | Documents |
| Feature | KNOWN DEFECT |
| Test type | Security, Negative |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `DocumentE2E#attachByNonUploader` (1 execution(s)). Summary: KNOWN DEFECT: a document uploaded by user A can be attached to a case by user B (uploader not checked) |
| API / component | POST /cases |
| Expected HTTP status / response | 4xx expected (KNOWN DEFECT: another user's staged document can be attached) |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - known-defect profile (expected to fail until fixed) |
| Last result | **FAIL (known defect)** (1 execution(s)) |

### E2E-DOC-12 - a document is stored under staged/<id> until the case exists, then moved to cases/<case id>/<document id> and still downloads
| Field | Value |
|---|---|
| Module | Documents |
| Feature | a document is stored under staged/<id> until the case exists, then moved to cases/<case id |
| Test type | Functional, Database, Integration |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `LaterFeaturesE2E#documentKeyMovesWithTheCase` (1 execution(s)). Summary: a document is stored under staged/<id> until the case exists, then moved to cases/<case id>/<document id> and still downloads |
| API / component | POST /documents, POST /cases, GET /documents/{id}/content |
| Expected HTTP status / response | 200 upload; 201 case; 200 download by the assignee |
| Expected DB state | key staged/<id> before the case, cases/<case id>/<document id> after; state ATTACHED |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-FLT-01 - database outage: overall health goes DOWN, API answers with a server error (not a hang or 2xx), full recovery without restarting the service, data intact
| Field | Value |
|---|---|
| Module | Resilience |
| Feature | database outage |
| Test type | Fault injection, Performance / reliability |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; `E2E_COMPOSE_DIR` set; local sandbox only (stops containers) |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `ResilienceE2E#databaseOutage` (1 execution(s)). Summary: database outage: overall health goes DOWN, API answers with a server error (not a hang or 2xx), full recovery without restarting the service, data intact |
| API / component | PostgreSQL stop/start |
| Expected HTTP status / response | 5xx without leaking driver details; recovers with no service restart |
| Expected DB state | case intact after recovery |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - fault profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-FLT-02 - identity provider outage: already-issued tokens keep working or are refused cleanly; never a 5xx stack trace; recovery after restart
| Field | Value |
|---|---|
| Module | Resilience |
| Feature | identity provider outage |
| Test type | Fault injection |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; `E2E_COMPOSE_DIR` set; local sandbox only (stops containers) |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `ResilienceE2E#identityProviderOutage` (1 execution(s)). Summary: identity provider outage: already-issued tokens keep working or are refused cleanly; never a 5xx stack trace; recovery after restart |
| API / component | Keycloak stop/start |
| Expected HTTP status / response | previously issued token still accepted (200), no stack trace; new logins work after restart |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - fault profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-FLT-03 - outbox survives a database restart: queued rows are delivered afterwards, none lost or duplicated
| Field | Value |
|---|---|
| Module | Resilience |
| Feature | outbox survives a database restart |
| Test type | Fault injection, Messaging / event-driven |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`; `E2E_COMPOSE_DIR` set; local sandbox only (stops containers) |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `ResilienceE2E#outboxAcrossRestart` (1 execution(s)). Summary: outbox survives a database restart: queued rows are delivered afterwards, none lost or duplicated |
| API / component | PostgreSQL restart |
| Expected HTTP status / response | - |
| Expected DB state | outbox rows delivered after restart; no duplicates |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - fault profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-GAP-01 - a district referral returns to the officer who sent it (the supervisor), not to the case owner
| Field | Value |
|---|---|
| Module | Later features (BRD gap fixes) |
| Feature | a district referral returns to the officer who sent it (the supervisor), not to the case o |
| Test type | Functional, Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `LaterFeaturesE2E#districtReturnsToReferrer` (1 execution(s)). Summary: a district referral returns to the officer who sent it (the supervisor), not to the case owner |
| API / component | POST /cases/{id}/actions (ESCALATE, FORWARD_DISTRICT, SUBMIT_TO_LEGAL) |
| Expected HTTP status / response | 200 each |
| Expected DB state | after the district outcome assigned_to = the supervisor who forwarded; owner_id unchanged |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-GAP-02 - a district referral sent by the owner returns to the owner
| Field | Value |
|---|---|
| Module | Later features (BRD gap fixes) |
| Feature | a district referral sent by the owner returns to the owner |
| Test type | Functional, Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `LaterFeaturesE2E#districtReturnsToOwnerWhenOwnerSent` (1 execution(s)). Summary: a district referral sent by the owner returns to the owner |
| API / component | POST /cases/{id}/actions (FORWARD_DISTRICT, SUBMIT_TO_LEGAL) |
| Expected HTTP status / response | 200 each |
| Expected DB state | assigned_to = the owner who forwarded |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-GAP-03 - a case that is waiting for an officer is given to the next active officer by the background job, and the event log shows it
| Field | Value |
|---|---|
| Module | Later features (BRD gap fixes) |
| Feature | a case that is waiting for an officer is given to the next active officer by the backgroun |
| Test type | Functional, Messaging / event-driven, Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `LaterFeaturesE2E#waitingCaseIsPickedUp` (1 execution(s)). Summary: a case that is waiting for an officer is given to the next active officer by the background job, and the event log shows it |
| API / component | background job (unassigned-case pickup) |
| Expected HTTP status / response | - |
| Expected DB state | a case with no assignee gets one of the two Legal Officers within 90 s; status unchanged |
| Expected events / side effects | event AUTO_ASSIGN by a system actor |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-GAP-04 - an assigned case is not touched by the pickup job
| Field | Value |
|---|---|
| Module | Later features (BRD gap fixes) |
| Feature | an assigned case is not touched by the pickup job |
| Test type | Functional, Database |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `LaterFeaturesE2E#assignedCaseIsLeftAlone` (1 execution(s)). Summary: an assigned case is not touched by the pickup job |
| API / component | background job (unassigned-case pickup) |
| Expected HTTP status / response | - |
| Expected DB state | an assigned case keeps its assignee; no event added |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-GAP-05 - the creator's readable name is stored with the case, next to the creator id
| Field | Value |
|---|---|
| Module | Later features (BRD gap fixes) |
| Feature | the creator's readable name is stored with the case, next to the creator id |
| Test type | Database |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `LaterFeaturesE2E#createdByName` (1 execution(s)). Summary: the creator's readable name is stored with the case, next to the creator id |
| API / component | POST /cases |
| Expected HTTP status / response | 201 |
| Expected DB state | created_by = submitter id; created_by_name = the name returned by /me |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-01 - submit NIN: 201, persisted case, events, documents, outbox
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | submit NIN |
| Test type | Functional, Positive, API, Database, Messaging / event-driven |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#happyPathNin` (1 execution(s)). Summary: submit NIN: 201, persisted case, events, documents, outbox |
| API / component | POST /cases |
| Expected HTTP status / response | 201 + applicationId CSP-yyyy-nnnnnnnnn, status UNDER_REVIEW |
| Expected DB state | cs_case row (reporter, assignee, version 1, closed_at null); 2 documents ATTACHED with SHA-256 |
| Expected events / side effects | events SUBMIT, REVIEW; outbox rows reach SENT (set stop-listed, status message, STOP_LIST_SUBMITTED) |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-02 - submit AIN works the same way
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | submit AIN works the same way |
| Test type | Functional, Positive |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#happyPathAin` (1 execution(s)). Summary: submit AIN works the same way |
| API / component | POST /cases (AIN) |
| Expected HTTP status / response | 201 |
| Expected DB state | id_type = AIN |
| Expected events / side effects | events SUBMIT, REVIEW |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-03 - a legal officer may also submit and is never assigned their own case
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | a legal officer may also submit and is never assigned their own case |
| Test type | Functional, Positive |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#officerSubmits` (1 execution(s)). Summary: a legal officer may also submit and is never assigned their own case |
| API / component | POST /cases as legal officer |
| Expected HTTP status / response | 201 |
| Expected DB state | assignee is the other legal officer |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-04 - round-robin assignment alternates between the two legal officers
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | round-robin assignment alternates between the two legal officers |
| Test type | Functional |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#roundRobin` (1 execution(s)). Summary: round-robin assignment alternates between the two legal officers |
| API / component | POST /cases x4 |
| Expected HTTP status / response | 201 each |
| Expected DB state | assignees alternate between the two officers |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-05 - missing/blank <param> gives 422 VALIDATION naming the field
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | missing/blank <param> gives 422 VALIDATION naming the field |
| Test type | Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#missingMandatory` (parameterised, 4 execution(s)). Summary: missing/blank <param> gives 422 VALIDATION naming the field |
| API / component | POST /cases |
| Expected HTTP status / response | 422 VALIDATION naming the field |
| Expected DB state | no case row |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (4 execution(s)) |

### E2E-INT-06 - terms not accepted, missing or false gives 422
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | terms not accepted, missing or false gives 422 |
| Test type | Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#termsMustBeAccepted` (1 execution(s)). Summary: terms not accepted, missing or false gives 422 |
| API / component | POST /cases |
| Expected HTTP status / response | 422 |
| Expected DB state | no case row |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-07 - unsupported values: idType, reason, entity, OTHER without text
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | unsupported values |
| Test type | Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#unsupportedValues` (1 execution(s)). Summary: unsupported values: idType, reason, entity, OTHER without text |
| API / component | POST /cases |
| Expected HTTP status / response | 422 (reasonComment / requestingEntityOther named for OTHER) |
| Expected DB state | no case row |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-08 - length boundaries: idValue 50/51, email 254/255, phone 30/31, country 10/11
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | length boundaries |
| Test type | Boundary |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#lengthBoundaries` (1 execution(s)). Summary: length boundaries: idValue 50/51, email 254/255, phone 30/31, country 10/11 |
| API / component | POST /cases |
| Expected HTTP status / response | 201 at the limit, 422 one above |
| Expected DB state | rows at the limit stored |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-09 - malformed bodies: empty, array, wrong types, wrong content type
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | malformed bodies |
| Test type | Negative, API |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#malformedBodies` (1 execution(s)). Summary: malformed bodies: empty, array, wrong types, wrong content type |
| API / component | POST /cases |
| Expected HTTP status / response | 400 / 422 / 415 REQUEST_REJECTED |
| Expected DB state | no case row |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-10 - unicode and special characters are stored verbatim
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | unicode and special characters are stored verbatim |
| Test type | Positive |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#unicode` (1 execution(s)). Summary: unicode and special characters are stored verbatim |
| API / component | POST /cases, GET /cases/{id} |
| Expected HTTP status / response | 201 |
| Expected DB state | text stored and returned verbatim |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-11 - identifiers are trimmed and upper-cased, and the duplicate check uses the normalised value
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | identifiers are trimmed and upper-cased, and the duplicate check uses the normalised value |
| Test type | Functional, Boundary |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#normalisation` (1 execution(s)). Summary: identifiers are trimmed and upper-cased, and the duplicate check uses the normalised value |
| API / component | POST /cases |
| Expected HTTP status / response | 201 then 409 ALREADY_OPEN |
| Expected DB state | id_type/id_value stored trimmed + upper-case |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-12 - second open case for the same NIN: 409 ALREADY_OPEN, nothing persisted, documents stay reusable
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | second open case for the same NIN |
| Test type | Negative, Database |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#duplicateOpenCase` (1 execution(s)). Summary: second open case for the same NIN: 409 ALREADY_OPEN, nothing persisted, documents stay reusable |
| API / component | POST /cases |
| Expected HTTP status / response | 409 ALREADY_OPEN |
| Expected DB state | one case row; second document set still STAGED and unattached |
| Expected events / side effects | no extra events |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-13 - mandatory documents: none, only one of two, unknown ids, already-used ids
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | mandatory documents |
| Test type | Negative, Database |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#documentRules` (1 execution(s)). Summary: mandatory documents: none, only one of two, unknown ids, already-used ids |
| API / component | POST /cases |
| Expected HTTP status / response | 422 DOCUMENTS_REQUIRED / DOCUMENT_NOT_AVAILABLE |
| Expected DB state | no case row; fresh documents remain STAGED |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-14 - idempotency: replay returns the original outcome without a second case; foreign or malformed key rejected
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | idempotency |
| Test type | Functional, API |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#idempotency` (1 execution(s)). Summary: idempotency: replay returns the original outcome without a second case; foreign or malformed key rejected |
| API / component | POST /cases + Idempotency-Key |
| Expected HTTP status / response | 201; replay 201 same applicationId; other user 409 IDEMPOTENCY_KEY_USED; malformed key 422 |
| Expected DB state | one row per key |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-15 - concurrency: 8 simultaneous submissions for one NIN create exactly one case
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | concurrency |
| Test type | Performance / reliability, Negative |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#concurrentDuplicates` (1 execution(s)). Summary: concurrency: 8 simultaneous submissions for one NIN create exactly one case |
| API / component | POST /cases x8 in parallel |
| Expected HTTP status / response | exactly one 201, rest 409 |
| Expected DB state | one case row; two documents attached |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-16 - concurrency: 6 simultaneous replays of one Idempotency-Key yield one case and no server error
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | concurrency |
| Test type | Performance / reliability |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#concurrentSameKey` (1 execution(s)). Summary: concurrency: 6 simultaneous replays of one Idempotency-Key yield one case and no server error |
| API / component | POST /cases x6 in parallel, same key |
| Expected HTTP status / response | no 5xx, at least one 201 |
| Expected DB state | one row per key |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-17 - date of birth: valid, leap day, invalid format, impossible date
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | date of birth |
| Test type | Boundary, Negative |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#dateOfBirth` (1 execution(s)). Summary: date of birth: valid, leap day, invalid format, impossible date |
| API / component | POST /cases |
| Expected HTTP status / response | 201 valid / leap day; 400 invalid or impossible |
| Expected DB state | date_of_birth stored |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-18 - application ids are unique and strictly increasing
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | application ids are unique and strictly increasing |
| Test type | Functional, Database |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#applicationIds` (1 execution(s)). Summary: application ids are unique and strictly increasing |
| API / component | POST /cases x5 |
| Expected HTTP status / response | 201 |
| Expected DB state | application-id sequence strictly increasing |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-19 - reference-data driven rules: DOB_MANDATORY setting changes behaviour without a restart
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | reference-data driven rules |
| Test type | Configuration / deployment, Functional |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#dobMandatorySetting` (1 execution(s)). Summary: reference-data driven rules: DOB_MANDATORY setting changes behaviour without a restart |
| API / component | PUT /admin/ref-data/SETTING/DOB_MANDATORY + POST /cases |
| Expected HTTP status / response | 422 naming dateOfBirth while on; 201 after restoring |
| Expected DB state | setting restored in finally block |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-INT-20 - submit with more than the configured number of files (UPLOAD_MAX_FILES=10) must be rejected
| Field | Value |
|---|---|
| Module | Case intake |
| Feature | submit with more than the configured number of files (UPLOAD_MAX_FILES=10) must be rejecte |
| Test type | Negative, Boundary |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `IntakeE2E#tooManyFiles` (1 execution(s)). Summary: submit with more than the configured number of files (UPLOAD_MAX_FILES=10) must be rejected |
| API / component | POST /cases with 12 files |
| Expected HTTP status / response | 422 expected (KNOWN DEFECT: service answers 201, limit not enforced) |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - known-defect profile (expected to fail until fixed) |
| Last result | **FAIL (known defect)** (1 execution(s)) |

### E2E-PERF-01 - 40 concurrent reads (queues, search, detail) from 10 parallel callers: no errors, p95 under 3 s
| Field | Value |
|---|---|
| Module | Performance smoke |
| Feature | 40 concurrent reads (queues, search, detail) from 10 parallel callers |
| Test type | Performance / reliability |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `PerfSmokeE2E#concurrentReads` (1 execution(s)). Summary: 40 concurrent reads (queues, search, detail) from 10 parallel callers: no errors, p95 under 3 s |
| API / component | GET /queues, /cases, /cases/{id} x40 |
| Expected HTTP status / response | 200, p95 < 3 s (observed 383 ms) |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - perf profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-PERF-02 - 20 distinct cases submitted concurrently: all 201, unique application ids, assignment spread over both officers
| Field | Value |
|---|---|
| Module | Performance smoke |
| Feature | 20 distinct cases submitted concurrently |
| Test type | Performance / reliability, Messaging / event-driven |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `PerfSmokeE2E#concurrentSubmissions` (1 execution(s)). Summary: 20 distinct cases submitted concurrently: all 201, unique application ids, assignment spread over both officers |
| API / component | POST /cases x20 in parallel |
| Expected HTTP status / response | all 201, 20 unique ids, assignment balanced (<= 4 apart), p95 < 8 s (observed 762 ms) |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - perf profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-PERF-03 - outbox drains: 20 fresh cases are fully delivered within 90 s
| Field | Value |
|---|---|
| Module | Performance smoke |
| Feature | outbox drains |
| Test type | Performance / reliability, Messaging / event-driven |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `PerfSmokeE2E#outboxDrain` (1 execution(s)). Summary: outbox drains: 20 fresh cases are fully delivered within 90 s |
| API / component | outbox poller |
| Expected HTTP status / response | 20 cases fully delivered within 90 s |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - perf profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-Q-01 - /me returns identity and roles of the caller, per user
| Field | Value |
|---|---|
| Module | Search and queues |
| Feature | /me returns identity and roles of the caller, per user |
| Test type | API, Security |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `QueryE2E#me` (1 execution(s)). Summary: /me returns identity and roles of the caller, per user |
| API / component | GET /me |
| Expected HTTP status / response | 200 with the caller's roles only |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-Q-02 - search by application id and by NIN (case-insensitive, trimmed) finds the case; blank and unknown return empty
| Field | Value |
|---|---|
| Module | Search and queues |
| Feature | search by application id and by NIN (case-insensitive, trimmed) finds the case; blank and  |
| Test type | Functional, API |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `QueryE2E#search` (1 execution(s)). Summary: search by application id and by NIN (case-insensitive, trimmed) finds the case; blank and unknown return empty |
| API / component | GET /cases?q= |
| Expected HTTP status / response | 200 finds by application id and NIN (case-insensitive, trimmed); blank/unknown empty; missing q 400 |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-Q-03 - identifiers are masked in lists and the full value is shown only in the detail
| Field | Value |
|---|---|
| Module | Search and queues |
| Feature | identifiers are masked in lists and the full value is shown only in the detail |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `QueryE2E#masking` (1 execution(s)). Summary: identifiers are masked in lists and the full value is shown only in the detail |
| API / component | GET /cases, GET /queues/{code}/cases |
| Expected HTTP status / response | identifier masked |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-Q-04 - detail visibility: reporter, assignee, supervisor, admin, auditor see it; unrelated officer / district officer do not
| Field | Value |
|---|---|
| Module | Search and queues |
| Feature | detail visibility |
| Test type | Security, API |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `QueryE2E#detailVisibility` (1 execution(s)). Summary: detail visibility: reporter, assignee, supervisor, admin, auditor see it; unrelated officer / district officer do not |
| API / component | GET /cases/{id} |
| Expected HTTP status / response | 200 reporter, assignee, supervisor, admin, auditor; 404 district officer / unknown id |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-Q-05 - search scope: submitter and district officer cannot find cases of others; legal officers can (searchAll role)
| Field | Value |
|---|---|
| Module | Search and queues |
| Feature | search scope |
| Test type | Security |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `QueryE2E#searchScope` (1 execution(s)). Summary: search scope: submitter and district officer cannot find cases of others; legal officers can (searchAll role) |
| API / component | GET /cases?q= |
| Expected HTTP status / response | submitter and district officer cannot find others' cases; legal officers can (searchAll) |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-Q-06 - queue list is role specific and counts match the paged total
| Field | Value |
|---|---|
| Module | Search and queues |
| Feature | queue list is role specific and counts match the paged total |
| Test type | Functional, API |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `QueryE2E#queues` (1 execution(s)). Summary: queue list is role specific and counts match the paged total |
| API / component | GET /queues, GET /queues/{code}/cases |
| Expected HTTP status / response | 200; queue count equals paged total; queue lists differ by role |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-Q-07 - queue paging: size is clamped to 1..100, negative page to 0, pages do not overlap
| Field | Value |
|---|---|
| Module | Search and queues |
| Feature | queue paging |
| Test type | Boundary, API |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `QueryE2E#paging` (1 execution(s)). Summary: queue paging: size is clamped to 1..100, negative page to 0, pages do not overlap |
| API / component | GET /queues/{code}/cases |
| Expected HTTP status / response | size clamped 1..100, negative page -> 0, pages disjoint, size=abc 400 |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-Q-08 - queue access: unknown queue and a queue the role does not own give 404
| Field | Value |
|---|---|
| Module | Search and queues |
| Feature | queue access |
| Test type | Security, Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `QueryE2E#queueAccess` (1 execution(s)). Summary: queue access: unknown queue and a queue the role does not own give 404 |
| API / component | GET /queues/{code}/cases |
| Expected HTTP status / response | 404 unknown queue and queue not owned by the role |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-Q-09 - a case moves between queues as its status changes
| Field | Value |
|---|---|
| Module | Search and queues |
| Feature | a case moves between queues as its status changes |
| Test type | Functional |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `QueryE2E#caseMovesBetweenQueues` (1 execution(s)). Summary: a case moves between queues as its status changes |
| API / component | GET /queues, GET /cases/{id} |
| Expected HTTP status / response | case visible in assignee's queues, status CLEARED after REJECT |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-Q-10 - /workflow exposes the active definition to any authenticated user and not to anonymous callers
| Field | Value |
|---|---|
| Module | Search and queues |
| Feature | /workflow exposes the active definition to any authenticated user and not to anonymous cal |
| Test type | API, Security |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `QueryE2E#workflowRead` (1 execution(s)). Summary: /workflow exposes the active definition to any authenticated user and not to anonymous callers |
| API / component | GET /workflow |
| Expected HTTP status / response | 200 for authenticated, 401 anonymous |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-REP-01 - anonymous is 401; roles without report access are 403
| Field | Value |
|---|---|
| Module | Reports |
| Feature | anonymous is 401; roles without report access are 403 |
| Test type | Security |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `ReportsE2E#authorisation` (1 execution(s)). Summary: anonymous is 401; roles without report access are 403 |
| API / component | GET /reports/guest-token |
| Expected HTTP status / response | 401 anonymous, 403 submitter/legal officer/district officer |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-REP-02 - permitted roles get 503 REPORTS_DISABLED when reports are off, or 404 for an unlisted dashboard when on; never a token for an unlisted dashboard
| Field | Value |
|---|---|
| Module | Reports |
| Feature | permitted roles get 503 REPORTS_DISABLED when reports are off, or 404 for an unlisted dash |
| Test type | Functional, Configuration / deployment |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `ReportsE2E#configuration` (1 execution(s)). Summary: permitted roles get 503 REPORTS_DISABLED when reports are off, or 404 for an unlisted dashboard when on; never a token for an unlisted dashboard |
| API / component | GET /reports/guest-token |
| Expected HTTP status / response | permitted roles get 404 for an unlisted dashboard (or 503 when reports are off); never a token |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-REP-03 - missing dashboard parameter gives 400
| Field | Value |
|---|---|
| Module | Reports |
| Feature | missing dashboard parameter gives 400 |
| Test type | Negative |
| Priority | P3 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `ReportsE2E#missingParam` (1 execution(s)). Summary: missing dashboard parameter gives 400 |
| API / component | GET /reports/guest-token |
| Expected HTTP status / response | 400 without dashboard |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-01 - health endpoint is public and shows no component details
| Field | Value |
|---|---|
| Module | Security |
| Feature | health endpoint is public and shows no component details |
| Test type | Security, Configuration / deployment |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#healthPublic` (1 execution(s)). Summary: health endpoint is public and shows no component details |
| API / component | GET /actuator/health |
| Expected HTTP status / response | 200 without component details |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-02 - prometheus needs the admin role: 401 anonymous, 403 submitter, 200 admin
| Field | Value |
|---|---|
| Module | Security |
| Feature | prometheus needs the admin role |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#prometheusProtected` (1 execution(s)). Summary: prometheus needs the admin role: 401 anonymous, 403 submitter, 200 admin |
| API / component | GET /actuator/prometheus |
| Expected HTTP status / response | 401 anonymous, 403 submitter, 200 admin |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-03 - <param> is not exposed even to an administrator
| Field | Value |
|---|---|
| Module | Security |
| Feature | <param> is not exposed even to an administrator |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#dangerousActuatorEndpointsNotExposed` (parameterised, 7 execution(s)). Summary: <param> is not exposed even to an administrator |
| API / component | GET /actuator/{env,beans,heapdump,...} |
| Expected HTTP status / response | not available to anyone (403/404) |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (7 execution(s)) |

### E2E-SEC-04 - GET <param> without a token is 401
| Field | Value |
|---|---|
| Module | Security |
| Feature | GET <param> without a token is 401 |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#getWithoutTokenIs401` (parameterised, 10 execution(s)). Summary: GET <param> without a token is 401 |
| API / component | 10 GET endpoints |
| Expected HTTP status / response | 401 without token |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (10 execution(s)) |

### E2E-SEC-05 - POST/PUT <param> without a token is 401
| Field | Value |
|---|---|
| Module | Security |
| Feature | POST/PUT <param> without a token is 401 |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#writeWithoutTokenIs401` (parameterised, 7 execution(s)). Summary: POST/PUT <param> without a token is 401 |
| API / component | 7 write endpoints |
| Expected HTTP status / response | 401 without token |
| Expected DB state | no change |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (7 execution(s)) |

### E2E-SEC-06 - malformed, tampered and unsigned tokens are rejected with 401
| Field | Value |
|---|---|
| Module | Security |
| Feature | malformed, tampered and unsigned tokens are rejected with 401 |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#badTokens` (1 execution(s)). Summary: malformed, tampered and unsigned tokens are rejected with 401 |
| API / component | any /api endpoint |
| Expected HTTP status / response | 401 for malformed, tampered, alg=none and expired tokens |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-07 - API responses carry the security headers and a correlation id
| Field | Value |
|---|---|
| Module | Security |
| Feature | API responses carry the security headers and a correlation id |
| Test type | Security |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#headers` (1 execution(s)). Summary: API responses carry the security headers and a correlation id |
| API / component | /api/** |
| Expected HTTP status / response | nosniff, DENY, no-referrer, X-Correlation-Id present; no Server header |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-08 - CORS allows the configured origin only
| Field | Value |
|---|---|
| Module | Security |
| Feature | CORS allows the configured origin only |
| Test type | Security |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#cors` (1 execution(s)). Summary: CORS allows the configured origin only |
| API / component | CORS preflight |
| Expected HTTP status / response | configured origin allowed, others not |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-09 - role checks: non-admin roles cannot use admin APIs, wrong roles cannot submit or act
| Field | Value |
|---|---|
| Module | Security |
| Feature | role checks |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#privilegeEscalation` (1 execution(s)). Summary: role checks: non-admin roles cannot use admin APIs, wrong roles cannot submit or act |
| API / component | admin APIs, POST /cases, actions |
| Expected HTTP status / response | 403 for wrong roles |
| Expected DB state | no change |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-10 - a user who is not assignee, owner, reporter and has no search-all role gets 404
| Field | Value |
|---|---|
| Module | Security |
| Feature | a user who is not assignee, owner, reporter and has no search-all role gets 404 |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#resourceLevelAccess` (1 execution(s)). Summary: a user who is not assignee, owner, reporter and has no search-all role gets 404 |
| API / component | GET /cases/{id} |
| Expected HTTP status / response | 404 (existence not revealed) |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-11 - SQL-injection strings are treated as data (search and create)
| Field | Value |
|---|---|
| Module | Security |
| Feature | SQL-injection strings are treated as data (search and create) |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#sqlInjection` (1 execution(s)). Summary: SQL-injection strings are treated as data (search and create) |
| API / component | GET /cases, POST /cases |
| Expected HTTP status / response | payload treated as data, no 5xx |
| Expected DB state | cs_case still intact |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-12 - stored script content is returned as inert JSON data (no sanitising, JSON content type, nosniff)
| Field | Value |
|---|---|
| Module | Security |
| Feature | stored script content is returned as inert JSON data (no sanitising, JSON content type, no |
| Test type | Security |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#xssPayload` (1 execution(s)). Summary: stored script content is returned as inert JSON data (no sanitising, JSON content type, nosniff) |
| API / component | POST /cases, GET /cases/{id} |
| Expected HTTP status / response | script text stored and returned inertly, JSON content type + nosniff |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-13 - mass assignment: server-controlled fields in the create body are ignored
| Field | Value |
|---|---|
| Module | Security |
| Feature | mass assignment |
| Test type | Security |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#massAssignment` (1 execution(s)). Summary: mass assignment: server-controlled fields in the create body are ignored |
| API / component | POST /cases |
| Expected HTTP status / response | 201, server-controlled fields in body ignored |
| Expected DB state | status, assignee, reporter set by server |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-14 - path traversal: file names are sanitised and ids are not used as paths
| Field | Value |
|---|---|
| Module | Security |
| Feature | path traversal |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#pathTraversal` (1 execution(s)). Summary: path traversal: file names are sanitised and ids are not used as paths |
| API / component | POST /documents, GET /documents/{id}/content |
| Expected HTTP status / response | sanitised names; traversal ids rejected |
| Expected DB state | file name has no separators |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-15 - error responses leak no stack traces or class names
| Field | Value |
|---|---|
| Module | Security |
| Feature | error responses leak no stack traces or class names |
| Test type | Security |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#noInternalsInErrors` (1 execution(s)). Summary: error responses leak no stack traces or class names |
| API / component | error responses |
| Expected HTTP status / response | no stack trace or class names |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-16 - search results mask the identifier, detail returns it in full only to permitted users
| Field | Value |
|---|---|
| Module | Security |
| Feature | search results mask the identifier, detail returns it in full only to permitted users |
| Test type | Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#piiMasking` (1 execution(s)). Summary: search results mask the identifier, detail returns it in full only to permitted users |
| API / component | GET /cases, GET /cases/{id} |
| Expected HTTP status / response | identifier masked in lists, full only in permitted detail |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-17 - reference data and workflow responses contain no secrets
| Field | Value |
|---|---|
| Module | Security |
| Feature | reference data and workflow responses contain no secrets |
| Test type | Security |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#noSecretsInConfigEndpoints` (1 execution(s)). Summary: reference data and workflow responses contain no secrets |
| API / component | GET /workflow, GET /ref-data/{type} |
| Expected HTTP status / response | no secrets in payload |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-SEC-18 - a 13 MB upload is refused before it reaches the application (no 5xx)
| Field | Value |
|---|---|
| Module | Security |
| Feature | a 13 MB upload is refused before it reaches the application (no 5xx) |
| Test type | Security, Performance / reliability |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `SecurityE2E#oversizeBody` (1 execution(s)). Summary: a 13 MB upload is refused before it reaches the application (no 5xx) |
| API / component | POST /documents (13 MB) |
| Expected HTTP status / response | 4xx, never 5xx |
| Expected DB state | no document row |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-01 - notice path: ISSUE_NOTICE -> RECORD_NOTICE_SERVICE -> CANCEL_RECORD ends CANCELLED with ID deactivation queued
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | notice path |
| Test type | Functional, Positive, Messaging / event-driven |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#noticeToCancel` (1 execution(s)). Summary: notice path: ISSUE_NOTICE -> RECORD_NOTICE_SERVICE -> CANCEL_RECORD ends CANCELLED with ID deactivation queued |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200 per step |
| Expected DB state | status CANCELLED; NOTICE stage recorded |
| Expected events / side effects | events SUBMIT, REVIEW, ISSUE_NOTICE, RECORD_NOTICE_SERVICE, CANCEL_RECORD; outbox DEACTIVATE_ID + CANCELLATION_APPROVED |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-02 - notice path: CLEAR_NOTICE after service clears the case and closes it
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | notice path |
| Test type | Functional, Positive |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#noticeCleared` (1 execution(s)). Summary: notice path: CLEAR_NOTICE after service clears the case and closes it |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200 |
| Expected DB state | CLEARED, closed_at set, stages closed |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-03 - interview path: FLAG_INTERVIEW -> RECORD_INTERVIEW -> CLEAR_FLAG
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | interview path |
| Test type | Functional, Positive |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#interviewCleared` (1 execution(s)). Summary: interview path: FLAG_INTERVIEW -> RECORD_INTERVIEW -> CLEAR_FLAG |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200 |
| Expected DB state | CLEARED, closed_at set; interview document attached |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-04 - interview then keep pending then notice
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | interview then keep pending then notice |
| Test type | Functional, Positive |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#interviewPendingThenNotice` (1 execution(s)). Summary: interview then keep pending then notice |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200 |
| Expected DB state | INTERVIEW_PENDING then NOTICE_ISSUED |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-05 - district path: forward, district officer returns with a comment, legal issues notice
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | district path |
| Test type | Functional, Positive |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#districtPath` (1 execution(s)). Summary: district path: forward, district officer returns with a comment, legal issues notice |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200 |
| Expected DB state | DISTRICT_REVIEW (assigned to district officer) -> DISTRICT_REVIEW_COMPLETED (back to legal) -> NOTICE_ISSUED |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-06 - SUBMIT_TO_LEGAL requires a comment and the DISTRICT document
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | SUBMIT_TO_LEGAL requires a comment and the DISTRICT document |
| Test type | Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#districtRules` (1 execution(s)). Summary: SUBMIT_TO_LEGAL requires a comment and the DISTRICT document |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 422 COMMENT_REQUIRED/VALIDATION and DOCUMENTS_REQUIRED |
| Expected DB state | status unchanged |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-07 - escalation path: ESCALATE then CANCEL_DEFECT
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | escalation path |
| Test type | Functional, Positive |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#escalatedDefect` (1 execution(s)). Summary: escalation path: ESCALATE then CANCEL_DEFECT |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200 |
| Expected DB state | ESCALATION stage then CANCELLED |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-08 - REJECT clears the case, closes it and queues the rejection notification
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | REJECT clears the case, closes it and queues the rejection notification |
| Test type | Functional, Positive, Messaging / event-driven |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#reject` (1 execution(s)). Summary: REJECT clears the case, closes it and queues the rejection notification |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200 |
| Expected DB state | CLEARED, closed_at set |
| Expected events / side effects | outbox CANCELLATION_REJECTED |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-09 - CANCEL_ALIEN is refused for a NIN (guard) and accepted for an AIN
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | CANCEL_ALIEN is refused for a NIN (guard) and accepted for an AIN |
| Test type | Negative, Functional |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#cancelAlienGuard` (1 execution(s)). Summary: CANCEL_ALIEN is refused for a NIN (guard) and accepted for an AIN |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 422 GUARD_FAILED for NIN; 200 for AIN |
| Expected DB state | NIN case unchanged |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-10 - guards on stage data: CANCEL_RECORD/CLEAR_NOTICE before service is recorded fail; ISSUE_NOTICE without interview notes after interview fails
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | guards on stage data |
| Test type | Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#stageGuards` (1 execution(s)). Summary: guards on stage data: CANCEL_RECORD/CLEAR_NOTICE before service is recorded fail; ISSUE_NOTICE without interview notes after interview fails |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 422 GUARD_FAILED |
| Expected DB state | status unchanged |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-11 - reversal: ED_APPROVE reactivates and closes; ED_APPROVE_REREG waits for re-registration
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | reversal |
| Test type | Functional, Positive, Messaging / event-driven |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#reversalApprove` (1 execution(s)). Summary: reversal: ED_APPROVE reactivates and closes; ED_APPROVE_REREG waits for re-registration |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200; ED_APPROVE reactivates, ED_APPROVE_REREG needs reRegistrationRequired=true (422 GUARD_FAILED otherwise) |
| Expected DB state | REVERSAL_APPROVED closed / RE_REGISTRATION_PENDING open |
| Expected events / side effects | outbox REACTIVATE_ID |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-12 - ED_REJECT needs a comment; with one the case becomes REVERSAL_REJECTED
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | ED_REJECT needs a comment; with one the case becomes REVERSAL_REJECTED |
| Test type | Negative, Positive |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#reversalReject` (1 execution(s)). Summary: ED_REJECT needs a comment; with one the case becomes REVERSAL_REJECTED |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 422 without comment; 200 with comment |
| Expected DB state | REVERSAL_REJECTED |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-13 - REQUEST_REVERSAL needs the REVERSAL document and a comment
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | REQUEST_REVERSAL needs the REVERSAL document and a comment |
| Test type | Negative, Security |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#reversalRules` (1 execution(s)). Summary: REQUEST_REVERSAL needs the REVERSAL document and a comment |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 422 DOCUMENTS_REQUIRED; 403 for submitter |
| Expected DB state | status unchanged |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-14 - roles: submitter, other legal officer, district officer, director and auditor cannot act on a case they do not own
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | roles |
| Test type | Security, Negative |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#authorisation` (1 execution(s)). Summary: roles: submitter, other legal officer, district officer, director and auditor cannot act on a case they do not own |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 403 or 404 for non-owner roles |
| Expected DB state | status unchanged; no new events |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-15 - supervisor may act on a case assigned to someone else only if the action is not assignee-bound; ADMIN cannot perform business actions
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | supervisor may act on a case assigned to someone else only if the action is not assignee-b |
| Test type | Security, Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#supervisorAndAdmin` (1 execution(s)). Summary: supervisor may act on a case assigned to someone else only if the action is not assignee-bound; ADMIN cannot perform business actions |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 403 for admin; supervisor result recorded as observation (403) |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-16 - system actions and unknown actions cannot be invoked through the API
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | system actions and unknown actions cannot be invoked through the API |
| Test type | Security, Negative |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#systemActions` (1 execution(s)). Summary: system actions and unknown actions cannot be invoked through the API |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 403 for system actions; 422 UNKNOWN_ACTION; 400/422 for missing action |
| Expected DB state | no new events |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-17 - action not available in the current status: 409 NOT_ALLOWED_IN_STATUS
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | action not available in the current status |
| Test type | Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#notAllowedInStatus` (1 execution(s)). Summary: action not available in the current status: 409 NOT_ALLOWED_IN_STATUS |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 403/409 NOT_ALLOWED_IN_STATUS |
| Expected DB state | status unchanged |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-18 - closed case rejects further actions with 409 CASE_CLOSED and records nothing
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | closed case rejects further actions with 409 CASE_CLOSED and records nothing |
| Test type | Negative |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#closedCase` (1 execution(s)). Summary: closed case rejects further actions with 409 CASE_CLOSED and records nothing |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 409 CASE_CLOSED |
| Expected DB state | no new events |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-19 - optimistic locking: stale expectedVersion gives 409 STALE_VERSION and leaves the case untouched
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | optimistic locking |
| Test type | Negative, Performance / reliability |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#staleVersion` (1 execution(s)). Summary: optimistic locking: stale expectedVersion gives 409 STALE_VERSION and leaves the case untouched |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 409 STALE_VERSION; without expectedVersion 200 |
| Expected DB state | case untouched on conflict |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-20 - version increases by exactly one per action and events are contiguous
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | version increases by exactly one per action and events are contiguous |
| Test type | Functional, Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#versionIncrements` (1 execution(s)). Summary: version increases by exactly one per action and events are contiguous |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200 |
| Expected DB state | version +1 per action; events contiguous (from_status = previous to_status) |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-21 - concurrency: two actions racing on the same version, exactly one wins
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | concurrency |
| Test type | Performance / reliability, Negative |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#racingActions` (1 execution(s)). Summary: concurrency: two actions racing on the same version, exactly one wins |
| API / component | POST /cases/{id}/actions x2 in parallel |
| Expected HTTP status / response | one 200, one 409 |
| Expected DB state | 3 events total; version +1 |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-22 - concurrency: ten identical actions without expectedVersion never corrupt state (one transition, others refused)
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | concurrency |
| Test type | Performance / reliability, Negative |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#racingWithoutVersion` (1 execution(s)). Summary: concurrency: ten identical actions without expectedVersion never corrupt state (one transition, others refused) |
| API / component | POST /cases/{id}/actions x10 in parallel |
| Expected HTTP status / response | no 5xx; exactly one 200 |
| Expected DB state | exactly one ESCALATE event |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-23 - missing required field <param> gives 422 VALIDATION
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | missing required field <param> gives 422 VALIDATION |
| Test type | Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#missingActionField` (parameterised, 1 execution(s)). Summary: missing required field <param> gives 422 VALIDATION |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 422 VALIDATION naming the missing required field |
| Expected DB state | status unchanged |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-23b - optional field <param> may be omitted
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | optional field <param> may be omitted |
| Test type | Functional, Boundary |
| Priority | P2 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#optionalActionField` (parameterised, 2 execution(s)). Summary: optional field <param> may be omitted |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200 when optional fields omitted |
| Expected DB state | - |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (2 execution(s)) |

### E2E-WF-24 - invalid values: unknown reference code, malformed date, wrong boolean type
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | invalid values |
| Test type | Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#invalidActionValues` (1 execution(s)). Summary: invalid values: unknown reference code, malformed date, wrong boolean type |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 422 for unknown reference code, malformed date, unknown unit |
| Expected DB state | status unchanged; no new events |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-25 - ADMIN_REASSIGN: comment required, unknown user refused, success moves the case and the new owner can act
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | ADMIN_REASSIGN |
| Test type | Functional, Negative |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#adminReassign` (1 execution(s)). Summary: ADMIN_REASSIGN: comment required, unknown user refused, success moves the case and the new owner can act |
| API / component | POST /cases/{id}/actions (ADMIN_REASSIGN) |
| Expected HTTP status / response | 422 without comment; 422 UNKNOWN_USER; 200 success; old owner 403 |
| Expected DB state | assignee changed, status unchanged |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-26 - event log is append-only at database level (UPDATE and DELETE rejected)
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | event log is append-only at database level (UPDATE and DELETE rejected) |
| Test type | Database, Security |
| Priority | P0 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#eventsAppendOnly` (1 execution(s)). Summary: event log is append-only at database level (UPDATE and DELETE rejected) |
| API / component | database |
| Expected HTTP status / response | UPDATE and DELETE on cs_case_event rejected |
| Expected DB state | events unchanged |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-27 - each action's comment, actor and correlation id are recorded in the event log
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | each action's comment, actor and correlation id are recorded in the event log |
| Test type | Functional, Database |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#eventAudit` (1 execution(s)). Summary: each action's comment, actor and correlation id are recorded in the event log |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200 |
| Expected DB state | event stores comment, actor and the caller's X-Correlation-Id |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-28 - CURRENT BEHAVIOUR (needs business confirmation): CANCELLED case stays open and blocks a new stop-listing for the same NIN
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | CURRENT BEHAVIOUR (needs business confirmation) |
| Test type | Functional |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#cancelledStaysOpen` (1 execution(s)). Summary: CURRENT BEHAVIOUR (needs business confirmation): CANCELLED case stays open and blocks a new stop-listing for the same NIN |
| API / component | POST /cases (second stop-listing) |
| Expected HTTP status / response | 409 ALREADY_OPEN after CANCELLED (CURRENT BEHAVIOUR, needs business confirmation) |
| Expected DB state | closed_at stays null for CANCELLED |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

### E2E-WF-29 - notice kept pending after service is recorded; NOTICE_PENDING still allows service recording, clearing and cancelling
| Field | Value |
|---|---|
| Module | Workflow actions |
| Feature | notice kept pending after service is recorded; NOTICE_PENDING still allows service recordi |
| Test type | Functional, Positive |
| Priority | P1 |
| Preconditions | Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e` |
| Test data | Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data |
| Execution steps | Executable specification: `WorkflowPathsE2E#noticePending` (1 execution(s)). Summary: notice kept pending after service is recorded; NOTICE_PENDING still allows service recording, clearing and cancelling |
| API / component | POST /cases/{id}/actions |
| Expected HTTP status / response | 200 |
| Expected DB state | NOTICE_PENDING reachable; RECORD_NOTICE_SERVICE keeps status; CANCEL_RECORD / CLEAR_NOTICE allowed |
| Expected events / side effects | - |
| Validation | Assertions in the test method |
| Cleanup | Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain |
| Automation status | Automated - default profile |
| Last result | **PASS** (1 execution(s)) |

## Not automated
| ID | Scenario | Reason | How to cover |
|---|---|---|---|
| UI-01 | Angular UI browser flows (submit form, officer worklist, action dialogs, admin screens) | Not automated: no browser E2E written; UI repo not analysed | Playwright against `http://localhost:4200` with the same users |
| SEC-X1 | TLS, HSTS and secure cookies | Not applicable in the sandbox (plain HTTP behind compose) | Test on the real ingress |
| SEC-X2 | Rate limiting / brute-force throttling of the API | Not implemented in the service (no such feature found) | Gateway-level test if introduced |
| INT-X1 | Real national-identity register lookup, `ID_NOT_FOUND`, `DOB_MISMATCH` | Stub only; blocked | Contract tests when the real adapter exists |
| INT-X2 | Real notification delivery (email/SMS) and template content | Stub only; blocked | Add provider sandbox tests |
| INT-X3 | Real lifecycle hooks (deactivate/reactivate ID) in the ID system | Stub only; blocked | Contract tests |
| MSG-X1 | Outbox retry, backoff, DEAD state, manual re-drive | Not testable: stubs always succeed and there is no failure injection point; no re-drive API exists | Needs a failing stub or a fault-injectable adapter |
| MSG-X2 | Two service instances competing for outbox rows and timers (SKIP LOCKED, advisory lock) | Not run (single service container) | `docker compose up --scale service=2` plus assertions; not executed |
| RPT-X1 | Superset embedded dashboard content and real guest token | Dashboards not configured in the default stack | Configure `REPORT_DASHBOARDS`, then add a test |
| REP-X2 | Superset down / slow while a guest token is requested (no timeout configured) | Not executed | Fault test with `docker compose stop superset` |
| DEP-X1 | Windows `up.ps1` / `down.ps1` launchers | Not executable in the Linux sandbox | Run on a Windows machine |
| DEP-X2 | Cold start from an empty database and upgrade from an older schema | Cold start was done manually earlier in development; upgrade path not tested | Add a migration test with an older dump |
| DEP-X3 | Backup/restore, log shipping, monitoring alert rules | Out of scope | Operational test |
| PERF-X1 | Load and capacity (hundreds of concurrent users, soak) | Not done; only a small smoke test exists | Dedicated tool (k6/Gatling) in a production-like environment |
| DATA-X1 | Document virus scanning, retention and deletion | Not implemented / not found | - |
