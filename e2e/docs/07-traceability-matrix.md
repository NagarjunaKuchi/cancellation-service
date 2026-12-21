# 07 Traceability matrix

> Generated 2026-12-21 by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `8291ecf`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.

No numbered business-requirement document (BRD clause list) was available to this assessment, so **features are derived from the implemented behaviour and the design documents** and are labelled FT-xx. Where a requirement tag such as CL-xx / CF-xx appears in the seed data it is only noted, a clause-level BRD trace was not possible.

## 1. Feature to tests
| Feature | Description | Tests | Executions | Result |
|---|---|---|---|---|
| FT-01 | Case intake and validation | INT-01, INT-02, INT-03, INT-05, INT-06, INT-07, INT-08, INT-09, INT-10, INT-11, INT-17, INT-18 | 15 | all PASS |
| FT-02 | Duplicate prevention (one open case per NIN/AIN) | DB-02, INT-11, INT-12, INT-15, WF-28 | 5 | all PASS |
| FT-03 | Idempotent submission | DB-03, INT-14, INT-16 | 3 | all PASS |
| FT-04 | Mandatory documents and document handling | DOC-01, DOC-02, DOC-03, DOC-04, DOC-05, DOC-06, DOC-09, DOC-10, DOC-12, INT-13, INT-20 | 11 | incl. known-defect failure: INT-20 |
| FT-05 | Document access control | DOC-07, DOC-08, DOC-11, SEC-14 | 4 | incl. known-defect failure: DOC-11 |
| FT-06 | Assignment (round robin, reassign) | INT-03, INT-04, PERF-02, WF-25 | 4 | all PASS |
| FT-07 | Workflow actions, guards and statuses | WF-01, WF-02, WF-03, WF-04, WF-05, WF-06, WF-07, WF-08, WF-09, WF-10, WF-11, WF-12, WF-13, WF-17, WF-18, WF-19, WF-20, WF-21, WF-22, WF-23, WF-23b, WF-24, WF-29 | 24 | all PASS |
| FT-08 | Authorisation of actions | SEC-09, WF-13, WF-14, WF-15, WF-16 | 5 | all PASS |
| FT-09 | Optimistic locking and concurrency | INT-15, INT-16, WF-19, WF-21, WF-22 | 5 | all PASS |
| FT-10 | Audit trail (append-only events) | DB-07, WF-20, WF-26, WF-27 | 4 | all PASS |
| FT-11 | Timers (auto-expiry) | ASY-01, ASY-02, ASY-03, ASY-04 | 4 | all PASS |
| FT-12 | Outbox / notifications / hooks | ASY-05, ASY-06, ASY-07, FLT-03, PERF-03, WF-01, WF-08, WF-11 | 8 | all PASS |
| FT-13 | Search, queues, visibility | Q-01, Q-02, Q-03, Q-04, Q-05, Q-06, Q-07, Q-08, Q-09, Q-10 | 10 | all PASS |
| FT-14 | PII masking and log hygiene | DB-09, Q-03, SEC-16 | 3 | incl. known-defect failure: DB-09 |
| FT-15 | Authentication and transport hardening | SEC-01, SEC-02, SEC-03, SEC-04, SEC-05, SEC-06, SEC-07, SEC-08, SEC-15, SEC-17, SEC-18 | 32 | all PASS |
| FT-16 | Injection and mass-assignment resistance | SEC-11, SEC-12, SEC-13 | 3 | all PASS |
| FT-17 | Workflow administration and versioning | ADM-01, ADM-02, ADM-03, ADM-04, ADM-04b, ADM-05, ADM-06 | 7 | all PASS |
| FT-18 | Reference data and settings | ADM-07, ADM-08, INT-19 | 3 | all PASS |
| FT-19 | Reports (guest token) | REP-01, REP-02, REP-03 | 3 | all PASS |
| FT-20 | Database schema integrity | DB-01, DB-04, DB-05, DB-06, DB-08 | 5 | all PASS |
| FT-21 | Resilience | FLT-01, FLT-02, FLT-03 | 3 | all PASS |
| FT-22 | Performance smoke | PERF-01, PERF-02, PERF-03 | 3 | all PASS |
| FT-23 | BRD gap fixes: district return to the referrer, waiting cases picked up, creator name | GAP-01, GAP-02, GAP-03, GAP-04, GAP-05 | 5 | all PASS |

## 2. API endpoint to tests
| Endpoint | Tests | Result |
|---|---|---|
| GET `/api/v1/me` | FLT-02, Q-01, SEC-04 | all PASS |
| POST `/api/v1/cases` | DB-02, DB-03, DB-09, DOC-11, INT-01, INT-02, INT-03, INT-04, INT-05, INT-06, INT-07, INT-08, INT-09, INT-10, INT-11, INT-12, INT-13, INT-14, INT-15, INT-16, INT-17, INT-18, INT-19, INT-20, PERF-02, SEC-05, SEC-09, SEC-11, SEC-12, SEC-13, WF-28 | incl. known-defect failure: INT-20, DOC-11, DB-09 |
| GET `/api/v1/cases?q=` | PERF-01, Q-02, Q-03, Q-05, SEC-04, SEC-11, SEC-16 | all PASS |
| GET `/api/v1/cases/{applicationId}` | INT-01, PERF-01, Q-04, SEC-10, SEC-16 | all PASS |
| POST `/api/v1/cases/{applicationId}/actions` | DOC-10, SEC-05, SEC-09, WF-01, WF-02, WF-03, WF-04, WF-05, WF-06, WF-07, WF-08, WF-09, WF-10, WF-11, WF-12, WF-13, WF-14, WF-15, WF-16, WF-17, WF-18, WF-19, WF-20, WF-21, WF-22, WF-23, WF-23b, WF-24, WF-25, WF-26, WF-27, WF-28, WF-29 | all PASS |
| GET `/api/v1/queues` | FLT-01, PERF-01, Q-06, Q-08, Q-09 | all PASS |
| GET `/api/v1/queues/{code}/cases?page&size` | Q-03, Q-06, Q-07, Q-08 | all PASS |
| POST `/api/v1/documents` | DOC-01, DOC-03, DOC-04, DOC-05, DOC-06, INT-20, SEC-14, SEC-18 | incl. known-defect failure: INT-20 |
| GET `/api/v1/documents/{id}/content` | DOC-02, DOC-07, DOC-08, DOC-09, SEC-14 | all PASS |
| GET `/api/v1/reports/guest-token?dashboard=` | REP-01, REP-02, REP-03 | all PASS |
| GET `/api/v1/workflow` | ADM-03, Q-10, SEC-17 | all PASS |
| GET `/api/v1/admin/workflow/versions` | ADM-01, ADM-02, SEC-09 | all PASS |
| POST `/api/v1/admin/workflow/validate` | ADM-01, ADM-03, ADM-04b | all PASS |
| POST `/api/v1/admin/workflow/drafts` | ADM-01, ADM-04 | all PASS |
| POST `/api/v1/admin/workflow/{version}/publish` | ADM-01, ADM-05, ADM-06 | all PASS |
| POST `/api/v1/admin/workflow/{version}/copy-to-draft` | ADM-05, ADM-06 | all PASS |
| GET `/api/v1/ref-data/{type}` | ADM-07, ADM-08, INT-19, SEC-17 | all PASS |
| PUT `/api/v1/admin/ref-data/{type}/{code}` | ADM-01, ADM-07, INT-19 | all PASS |
| GET `/actuator/health[/**], /actuator/info` | FLT-01, SEC-01 | all PASS |
| GET `/actuator/prometheus and other /actuator/**` | SEC-02, SEC-03 | all PASS |

## 3. Workflow action to tests (see 04 for evidence)
| Action | E2E classes referencing it | Executed events in evidence snapshot |
|---|---|---|
| REVIEW | IntakeE2E, WorkflowPathsE2E | 568 |
| ISSUE_NOTICE | QueryE2E, SecurityE2E, WorkflowPathsE2E, Flow (helper) | 64 |
| FLAG_INTERVIEW | WorkflowPathsE2E, Flow (helper) | 29 |
| FORWARD_DISTRICT | LaterFeaturesE2E, WorkflowPathsE2E, Flow (helper) | 22 |
| SUBMIT_TO_LEGAL | DocumentE2E, LaterFeaturesE2E, WorkflowPathsE2E, Flow (helper) | 5 |
| ESCALATE | DbIntegrityE2E, LaterFeaturesE2E, WorkflowPathsE2E, Flow (helper) | 31 |
| CANCEL_ALIEN | WorkflowPathsE2E, Flow (helper) | 5 |
| CANCEL_DEFECT | WorkflowPathsE2E, Flow (helper) | 5 |
| REJECT | AdminE2E, AsyncE2E, QueryE2E, WorkflowPathsE2E, Flow (helper) | 28 |
| RECORD_NOTICE_SERVICE | WorkflowPathsE2E, Flow (helper) | 45 |
| RECORD_INTERVIEW | AsyncE2E, WorkflowPathsE2E, Flow (helper) | 12 |
| KEEP_PENDING_NOTICE | WorkflowPathsE2E | 4 |
| KEEP_PENDING_INTERVIEW | WorkflowPathsE2E | 5 |
| CLEAR_FLAG | AsyncE2E, WorkflowPathsE2E | 7 |
| CLEAR_NOTICE | WorkflowPathsE2E | 7 |
| CANCEL_RECORD | WorkflowPathsE2E, Flow (helper) | 36 |
| AUTO_EXPIRY_180 | AsyncE2E, WorkflowPathsE2E | 4 |
| AUTO_EXPIRY_30 | AsyncE2E, WorkflowPathsE2E | 2 |
| REQUEST_REVERSAL | WorkflowPathsE2E, Flow (helper) | 19 |
| ED_APPROVE | WorkflowPathsE2E | 5 |
| ED_APPROVE_REREG | WorkflowPathsE2E | 4 |
| ED_REJECT | WorkflowPathsE2E | 4 |
| REREG_APPROVED | WorkflowPathsE2E | 0 |
| REREG_REJECTED | WorkflowPathsE2E | 0 |
| ADMIN_REASSIGN | WorkflowPathsE2E | 4 |

## 4. Gap analysis
- Actions with **no** successful execution in the evidence snapshot: REREG_APPROVED, REREG_REJECTED (see 04: two are untriggerable system actions; `KEEP_PENDING_NOTICE` is covered by E2E-WF-29, added after the snapshot).
- Tests that map to no feature and no endpoint: none.
- Endpoints without a test: none. Error codes without a test: `ID_NOT_FOUND`, `DOB_MISMATCH`, `NO_OPEN_STAGE`, `EXTENSION_EXHAUSTED`.
- Not covered at all: browser UI, TLS, real integrations, outbox failure/DEAD path, multi-instance behaviour, load (see 05 section 3 and 11).
