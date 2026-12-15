# 03 API inventory

> Generated 2026-12-15 by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `6d20d8a`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.

18 controller endpoints (`CaseController` 7, `DocumentController` 2, `ReportController` 1, `WorkflowController` 8) plus the actuator routes. Base path `/api/v1`. Errors are RFC 7807 problem documents with an additional `code`. Business validation answers **422**, bean validation / malformed input **400** (`REQUEST_REJECTED`), unauthenticated **401** (Spring Security), wrong role **403**, hidden or unknown resource **404**, conflicts **409**.

| # | Method | Path | Controller | Purpose | Authorisation | Persistence | Automated tests |
|---|---|---|---|---|---|---|---|
| 1 | GET | `/api/v1/me` | CaseController | Identity and roles of the caller | any authenticated | - | Q-01, SEC-04, FLT-02 |
| 2 | POST | `/api/v1/cases` | CaseController | Submit a stop-listing (create case) | STOPLIST_SUBMITTER, LEGAL_OFFICER (per workflow `intake.roles`) | cs_case, cs_document, cs_case_event, cs_outbox, cs_stage_record | INT-01, INT-02, INT-03, INT-04, INT-05, INT-06, INT-07, INT-08, INT-09, INT-10, INT-11, INT-12, INT-13, INT-14, INT-15, INT-16, INT-17, INT-18, INT-19, INT-20, SEC-05, SEC-09, SEC-11, SEC-12, SEC-13, DOC-11, WF-28, DB-02, DB-03, DB-09, PERF-02 |
| 3 | GET | `/api/v1/cases?q=` | CaseController | Search by application id or NIN/AIN (max 50) | any authenticated; results filtered by visibility | cs_case | Q-02, Q-03, Q-05, SEC-04, SEC-11, SEC-16, PERF-01 |
| 4 | GET | `/api/v1/cases/{applicationId}` | CaseController | Case detail, stages, events, documents | assignee, reporter, owner or searchAll roles | cs_case, cs_stage_record, cs_case_event, cs_document | Q-04, SEC-10, SEC-16, INT-01, PERF-01 |
| 5 | POST | `/api/v1/cases/{applicationId}/actions` | CaseController | Perform a workflow action | role + assignment per action definition | cs_case, cs_case_event, cs_stage_record, cs_document, cs_outbox | WF-01, WF-02, WF-03, WF-04, WF-05, WF-06, WF-07, WF-08, WF-09, WF-10, WF-11, WF-12, WF-13, WF-14, WF-15, WF-16, WF-17, WF-18, WF-19, WF-20, WF-21, WF-22, WF-24, WF-25, WF-26, WF-27, WF-28, WF-29, WF-23, WF-23b, DOC-10, SEC-05, SEC-09 |
| 6 | GET | `/api/v1/queues` | CaseController | Queues visible to the caller with counts | any authenticated; filtered by role | cs_case | Q-06, Q-08, Q-09, PERF-01, FLT-01 |
| 7 | GET | `/api/v1/queues/{code}/cases?page&size` | CaseController | Paged cases of a queue (size clamped 1..100) | role listed on the queue | cs_case | Q-03, Q-06, Q-07, Q-08 |
| 8 | POST | `/api/v1/documents` | DocumentController | Upload a staged document (multipart file + docType) | any authenticated | cs_document + local file | DOC-01, DOC-03, DOC-04, DOC-05, DOC-06, SEC-14, SEC-18, INT-20 |
| 9 | GET | `/api/v1/documents/{id}/content` | DocumentController | Download a document | uploader (staged) or anyone who may view the case | cs_document, cs_case | DOC-02, DOC-07, DOC-08, DOC-09, SEC-14 |
| 10 | GET | `/api/v1/reports/guest-token?dashboard=` | ReportController | Superset guest token | LEGAL_SUPERVISOR, EXECUTIVE_DIRECTOR, SYSTEM_ADMIN, AUDITOR | - | REP-01, REP-02, REP-03 |
| 11 | GET | `/api/v1/workflow` | WorkflowController | Active workflow definition | any authenticated | cs_workflow_config | Q-10, SEC-17, ADM-03 |
| 12 | GET | `/api/v1/admin/workflow/versions` | WorkflowController | List workflow versions | SYSTEM_ADMIN | cs_workflow_config | ADM-01, ADM-02, SEC-09 |
| 13 | POST | `/api/v1/admin/workflow/validate` | WorkflowController | Validate a definition (no persistence) | SYSTEM_ADMIN | - | ADM-01, ADM-03, ADM-04b |
| 14 | POST | `/api/v1/admin/workflow/drafts` | WorkflowController | Save a draft version | SYSTEM_ADMIN | cs_workflow_config | ADM-01, ADM-04 |
| 15 | POST | `/api/v1/admin/workflow/{version}/publish` | WorkflowController | Publish a draft | SYSTEM_ADMIN | cs_workflow_config | ADM-01, ADM-05, ADM-06 |
| 16 | POST | `/api/v1/admin/workflow/{version}/copy-to-draft` | WorkflowController | Copy any version into a new draft | SYSTEM_ADMIN | cs_workflow_config | ADM-05, ADM-06 |
| 17 | GET | `/api/v1/ref-data/{type}` | WorkflowController | Active reference items of a type | any authenticated (no role check) | cs_ref_data | ADM-07, ADM-08, SEC-17, INT-19 |
| 18 | PUT | `/api/v1/admin/ref-data/{type}/{code}` | WorkflowController | Create/update/deactivate a reference item | SYSTEM_ADMIN | cs_ref_data | ADM-01, ADM-07, INT-19 |
| 19 | GET | `/actuator/health[/**], /actuator/info` | Spring Actuator | Health and info (public) | public | - | SEC-01, FLT-01 |
| 20 | GET | `/actuator/prometheus and other /actuator/**` | Spring Actuator | Metrics (only health, info, prometheus are exposed) | ROLE_CAN_ADMIN | - | SEC-02, SEC-03 |

Every endpoint has at least one automated test. Endpoint-level business error codes seen in the code and asserted by tests: `VALIDATION`, `ALREADY_OPEN`, `IDEMPOTENCY_KEY_USED`, `DOCUMENTS_REQUIRED`, `DOCUMENT_NOT_AVAILABLE`, `FILE_TYPE`, `FILE_TOO_LARGE`, `UNKNOWN_ACTION`, `UNKNOWN_USER`, `GUARD_FAILED`, `COMMENT_REQUIRED` (reported as `VALIDATION` when the comment field is required), `NOT_ALLOWED_IN_STATUS`, `CASE_CLOSED`, `STALE_VERSION`, `NO_OPEN_STAGE`, `EXTENSION_EXHAUSTED`, `INVALID_WORKFLOW`, `NOT_A_DRAFT`, `REPORTS_DISABLED`. **Not reachable by any E2E test**: `ID_NOT_FOUND` and `DOB_MISMATCH` (the identity stub accepted every identifier and date of birth used; I did not read or configure the stub to make it refuse), `NO_OPEN_STAGE` and `EXTENSION_EXHAUSTED` (no seeded action extends a timer or writes a stage that may be missing).
