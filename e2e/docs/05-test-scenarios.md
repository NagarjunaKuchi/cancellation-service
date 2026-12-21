# 05 Comprehensive test scenario document

> Generated 2026-12-21 by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `8291ecf`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.

Scenarios are grouped by the categories A-L of the assessment brief. A test method can belong to several categories, so the per-category counts add up to more than 129. IDs are the same strings that appear in the Java `@DisplayName`s and in 06 and 07.

## 1. Scenario counts
| Category | Automated test methods |
|---|---|
| A. Functional | 40 |
| B. Positive | 16 |
| C. Negative | 38 |
| D. Boundary | 7 |
| E. API | 11 |
| F. Database | 29 |
| G. Integration | 1 |
| H. Messaging / event-driven | 15 |
| I. Security | 36 |
| J. Performance / reliability | 11 |
| K. Fault injection | 3 |
| L. Configuration / deployment | 5 |

## 2. Scenarios by category
### A. Functional (40 automated test methods)
- **E2E-ADM-02** versions list: exactly one ACTIVE version, newest first
- **E2E-ADM-03** validate accepts the active definition and reports errors for broken ones, without persisting anything
- **E2E-ADM-04b** OBSERVATION: a definition with no queues passes validation (nobody could then work any case)
- **E2E-ADM-06** publishing a copy: cases created earlier stay pinned to their version, new cases use the new one, both keep working
- **E2E-ADM-07** reference data upsert: create, read back, update, deactivate; validation of type, code and label
- **E2E-ASY-01** notice timer expiry auto-cancels the case (AUTO_EXPIRY_180) and queues deactivation + notification
- **E2E-ASY-02** interview timer expiry issues the notice automatically (AUTO_EXPIRY_30) and reassigns to the case owner
- **E2E-DOC-08** an attached document follows case visibility: assignee, reporter and oversight roles read it, unrelated roles get 404
- **E2E-DOC-12** a document is stored under staged/<id> until the case exists, then moved to cases/<case id>/<document id> and still downloads
- **E2E-GAP-01** a district referral returns to the officer who sent it (the supervisor), not to the case owner
- **E2E-GAP-02** a district referral sent by the owner returns to the owner
- **E2E-GAP-03** a case that is waiting for an officer is given to the next active officer by the background job, and the event log shows it
- **E2E-GAP-04** an assigned case is not touched by the pickup job
- **E2E-INT-01** submit NIN: 201, persisted case, events, documents, outbox
- **E2E-INT-02** submit AIN works the same way
- **E2E-INT-03** a legal officer may also submit and is never assigned their own case
- **E2E-INT-04** round-robin assignment alternates between the two legal officers
- **E2E-INT-11** identifiers are trimmed and upper-cased, and the duplicate check uses the normalised value
- **E2E-INT-14** idempotency: replay returns the original outcome without a second case; foreign or malformed key rejected
- **E2E-INT-18** application ids are unique and strictly increasing
- **E2E-INT-19** reference-data driven rules: DOB_MANDATORY setting changes behaviour without a restart
- **E2E-Q-02** search by application id and by NIN (case-insensitive, trimmed) finds the case; blank and unknown return empty
- **E2E-Q-06** queue list is role specific and counts match the paged total
- **E2E-Q-09** a case moves between queues as its status changes
- **E2E-REP-02** permitted roles get 503 REPORTS_DISABLED when reports are off, or 404 for an unlisted dashboard when on; never a token for an unlisted dashboard
- **E2E-WF-01** notice path: ISSUE_NOTICE -> RECORD_NOTICE_SERVICE -> CANCEL_RECORD ends CANCELLED with ID deactivation queued
- **E2E-WF-02** notice path: CLEAR_NOTICE after service clears the case and closes it
- **E2E-WF-03** interview path: FLAG_INTERVIEW -> RECORD_INTERVIEW -> CLEAR_FLAG
- **E2E-WF-04** interview then keep pending then notice
- **E2E-WF-05** district path: forward, district officer returns with a comment, legal issues notice
- **E2E-WF-07** escalation path: ESCALATE then CANCEL_DEFECT
- **E2E-WF-08** REJECT clears the case, closes it and queues the rejection notification
- **E2E-WF-09** CANCEL_ALIEN is refused for a NIN (guard) and accepted for an AIN
- **E2E-WF-11** reversal: ED_APPROVE reactivates and closes; ED_APPROVE_REREG waits for re-registration
- **E2E-WF-20** version increases by exactly one per action and events are contiguous
- **E2E-WF-23b** optional field <param> may be omitted
- **E2E-WF-25** ADMIN_REASSIGN: comment required, unknown user refused, success moves the case and the new owner can act
- **E2E-WF-27** each action's comment, actor and correlation id are recorded in the event log
- **E2E-WF-28** CURRENT BEHAVIOUR (needs business confirmation): CANCELLED case stays open and blocks a new stop-listing for the same NIN
- **E2E-WF-29** notice kept pending after service is recorded; NOTICE_PENDING still allows service recording, clearing and cancelling

### B. Positive (16 automated test methods)
- **E2E-DOC-01** valid pdf, png and jpg are accepted and stored as STAGED with size, type and SHA-256
- **E2E-DOC-02** content round-trip: downloaded bytes equal uploaded bytes
- **E2E-INT-01** submit NIN: 201, persisted case, events, documents, outbox
- **E2E-INT-02** submit AIN works the same way
- **E2E-INT-03** a legal officer may also submit and is never assigned their own case
- **E2E-INT-10** unicode and special characters are stored verbatim
- **E2E-WF-01** notice path: ISSUE_NOTICE -> RECORD_NOTICE_SERVICE -> CANCEL_RECORD ends CANCELLED with ID deactivation queued
- **E2E-WF-02** notice path: CLEAR_NOTICE after service clears the case and closes it
- **E2E-WF-03** interview path: FLAG_INTERVIEW -> RECORD_INTERVIEW -> CLEAR_FLAG
- **E2E-WF-04** interview then keep pending then notice
- **E2E-WF-05** district path: forward, district officer returns with a comment, legal issues notice
- **E2E-WF-07** escalation path: ESCALATE then CANCEL_DEFECT
- **E2E-WF-08** REJECT clears the case, closes it and queues the rejection notification
- **E2E-WF-11** reversal: ED_APPROVE reactivates and closes; ED_APPROVE_REREG waits for re-registration
- **E2E-WF-12** ED_REJECT needs a comment; with one the case becomes REVERSAL_REJECTED
- **E2E-WF-29** notice kept pending after service is recorded; NOTICE_PENDING still allows service recording, clearing and cancelling

### C. Negative (38 automated test methods)
- **E2E-ADM-04** saving an invalid draft is refused with INVALID_WORKFLOW and creates no version
- **E2E-ADM-05** publish rules: unknown version 404, non-draft 409 NOT_A_DRAFT
- **E2E-ADM-07** reference data upsert: create, read back, update, deactivate; validation of type, code and label
- **E2E-ADM-08** ref-data list for an unknown type is empty, not an error
- **E2E-ASY-03** timers that are not due, or whose stage is already closed, do not fire
- **E2E-DOC-03** rejected: disallowed extension, content not matching the extension, empty file, unreadable (<4 bytes)
- **E2E-DOC-05** unknown or missing document category, missing file part
- **E2E-DOC-06** stored file name is sanitised: path separators cannot survive
- **E2E-DOC-09** unknown and malformed document ids: 404 / 400
- **E2E-DOC-10** action documents: wrong-category document does not satisfy a mandatory requirement
- **E2E-DOC-11** KNOWN DEFECT: a document uploaded by user A can be attached to a case by user B (uploader not checked)
- **E2E-INT-05** missing/blank <param> gives 422 VALIDATION naming the field
- **E2E-INT-06** terms not accepted, missing or false gives 422
- **E2E-INT-07** unsupported values: idType, reason, entity, OTHER without text
- **E2E-INT-09** malformed bodies: empty, array, wrong types, wrong content type
- **E2E-INT-12** second open case for the same NIN: 409 ALREADY_OPEN, nothing persisted, documents stay reusable
- **E2E-INT-13** mandatory documents: none, only one of two, unknown ids, already-used ids
- **E2E-INT-15** concurrency: 8 simultaneous submissions for one NIN create exactly one case
- **E2E-INT-17** date of birth: valid, leap day, invalid format, impossible date
- **E2E-INT-20** submit with more than the configured number of files (UPLOAD_MAX_FILES=10) must be rejected
- **E2E-Q-08** queue access: unknown queue and a queue the role does not own give 404
- **E2E-REP-03** missing dashboard parameter gives 400
- **E2E-WF-06** SUBMIT_TO_LEGAL requires a comment and the DISTRICT document
- **E2E-WF-09** CANCEL_ALIEN is refused for a NIN (guard) and accepted for an AIN
- **E2E-WF-10** guards on stage data: CANCEL_RECORD/CLEAR_NOTICE before service is recorded fail; ISSUE_NOTICE without interview notes after interview fails
- **E2E-WF-12** ED_REJECT needs a comment; with one the case becomes REVERSAL_REJECTED
- **E2E-WF-13** REQUEST_REVERSAL needs the REVERSAL document and a comment
- **E2E-WF-14** roles: submitter, other legal officer, district officer, director and auditor cannot act on a case they do not own
- **E2E-WF-15** supervisor may act on a case assigned to someone else only if the action is not assignee-bound; ADMIN cannot perform business actions
- **E2E-WF-16** system actions and unknown actions cannot be invoked through the API
- **E2E-WF-17** action not available in the current status: 409 NOT_ALLOWED_IN_STATUS
- **E2E-WF-18** closed case rejects further actions with 409 CASE_CLOSED and records nothing
- **E2E-WF-19** optimistic locking: stale expectedVersion gives 409 STALE_VERSION and leaves the case untouched
- **E2E-WF-21** concurrency: two actions racing on the same version, exactly one wins
- **E2E-WF-22** concurrency: ten identical actions without expectedVersion never corrupt state (one transition, others refused)
- **E2E-WF-23** missing required field <param> gives 422 VALIDATION
- **E2E-WF-24** invalid values: unknown reference code, malformed date, wrong boolean type
- **E2E-WF-25** ADMIN_REASSIGN: comment required, unknown user refused, success moves the case and the new owner can act

### D. Boundary (7 automated test methods)
- **E2E-DOC-04** size boundary: exactly 10 MB accepted, 10 MB + 1 byte refused with FILE_TOO_LARGE
- **E2E-INT-08** length boundaries: idValue 50/51, email 254/255, phone 30/31, country 10/11
- **E2E-INT-11** identifiers are trimmed and upper-cased, and the duplicate check uses the normalised value
- **E2E-INT-17** date of birth: valid, leap day, invalid format, impossible date
- **E2E-INT-20** submit with more than the configured number of files (UPLOAD_MAX_FILES=10) must be rejected
- **E2E-Q-07** queue paging: size is clamped to 1..100, negative page to 0, pages do not overlap
- **E2E-WF-23b** optional field <param> may be omitted

### E. API (11 automated test methods)
- **E2E-ADM-03** validate accepts the active definition and reports errors for broken ones, without persisting anything
- **E2E-DOC-02** content round-trip: downloaded bytes equal uploaded bytes
- **E2E-INT-01** submit NIN: 201, persisted case, events, documents, outbox
- **E2E-INT-09** malformed bodies: empty, array, wrong types, wrong content type
- **E2E-INT-14** idempotency: replay returns the original outcome without a second case; foreign or malformed key rejected
- **E2E-Q-01** /me returns identity and roles of the caller, per user
- **E2E-Q-02** search by application id and by NIN (case-insensitive, trimmed) finds the case; blank and unknown return empty
- **E2E-Q-04** detail visibility: reporter, assignee, supervisor, admin, auditor see it; unrelated officer / district officer do not
- **E2E-Q-06** queue list is role specific and counts match the paged total
- **E2E-Q-07** queue paging: size is clamped to 1..100, negative page to 0, pages do not overlap
- **E2E-Q-10** /workflow exposes the active definition to any authenticated user and not to anonymous callers

### F. Database (29 automated test methods)
- **E2E-ADM-02** versions list: exactly one ACTIVE version, newest first
- **E2E-ADM-04** saving an invalid draft is refused with INVALID_WORKFLOW and creates no version
- **E2E-ADM-06** publishing a copy: cases created earlier stay pinned to their version, new cases use the new one, both keep working
- **E2E-ADM-07** reference data upsert: create, read back, update, deactivate; validation of type, code and label
- **E2E-ASY-06** duplicate dedupe_key is rejected by the database (at-most-once enqueue)
- **E2E-ASY-07** outbox state machine: only PENDING/SENT/FAILED/DEAD allowed
- **E2E-DB-01** the schema was built by the db_scripts (no Flyway): database and schema cancellation, 8 tables, reference data and workflow v1 seeded
- **E2E-DB-02** only one open case per identifier: unique partial index rejects a second open row
- **E2E-DB-03** idempotency key is unique across cases
- **E2E-DB-04** event table is partitioned and future partitions exist (timer job maintains 12 months ahead)
- **E2E-DB-05** foreign keys: stage records and documents cannot point at a missing case; events and outbox have no FK (known design gap)
- **E2E-DB-06** application ids follow CSP-yyyy-nnnnnnnnn and are unique across all cases
- **E2E-DB-07** optimistic-lock version on a case only ever increases, and equals the number of applied actions
- **E2E-DB-08** closed_at is set iff the status is terminal in the workflow (CLEARED, REVERSAL_APPROVED)
- **E2E-DB-09** KNOWN DEFECT: no NIN/AIN value may appear in the service log (Hibernate JDBC error logger prints the unique-key detail)
- **E2E-DOC-01** valid pdf, png and jpg are accepted and stored as STAGED with size, type and SHA-256
- **E2E-DOC-12** a document is stored under staged/<id> until the case exists, then moved to cases/<case id>/<document id> and still downloads
- **E2E-GAP-01** a district referral returns to the officer who sent it (the supervisor), not to the case owner
- **E2E-GAP-02** a district referral sent by the owner returns to the owner
- **E2E-GAP-03** a case that is waiting for an officer is given to the next active officer by the background job, and the event log shows it
- **E2E-GAP-04** an assigned case is not touched by the pickup job
- **E2E-GAP-05** the creator's readable name is stored with the case, next to the creator id
- **E2E-INT-01** submit NIN: 201, persisted case, events, documents, outbox
- **E2E-INT-12** second open case for the same NIN: 409 ALREADY_OPEN, nothing persisted, documents stay reusable
- **E2E-INT-13** mandatory documents: none, only one of two, unknown ids, already-used ids
- **E2E-INT-18** application ids are unique and strictly increasing
- **E2E-WF-20** version increases by exactly one per action and events are contiguous
- **E2E-WF-26** event log is append-only at database level (UPDATE and DELETE rejected)
- **E2E-WF-27** each action's comment, actor and correlation id are recorded in the event log

### G. Integration (1 automated test methods)
- **E2E-DOC-12** a document is stored under staged/<id> until the case exists, then moved to cases/<case id>/<document id> and still downloads

### H. Messaging / event-driven (15 automated test methods)
- **E2E-ASY-01** notice timer expiry auto-cancels the case (AUTO_EXPIRY_180) and queues deactivation + notification
- **E2E-ASY-02** interview timer expiry issues the notice automatically (AUTO_EXPIRY_30) and reassigns to the case owner
- **E2E-ASY-03** timers that are not due, or whose stage is already closed, do not fire
- **E2E-ASY-04** timer action is not repeated: exactly one AUTO_EXPIRY_180 event per case
- **E2E-ASY-05** outbox rows reach SENT with attempts >= 1, unique dedupe keys, kinds HOOK/NOTIFY, no row stuck PENDING
- **E2E-ASY-06** duplicate dedupe_key is rejected by the database (at-most-once enqueue)
- **E2E-ASY-07** outbox state machine: only PENDING/SENT/FAILED/DEAD allowed
- **E2E-FLT-03** outbox survives a database restart: queued rows are delivered afterwards, none lost or duplicated
- **E2E-GAP-03** a case that is waiting for an officer is given to the next active officer by the background job, and the event log shows it
- **E2E-INT-01** submit NIN: 201, persisted case, events, documents, outbox
- **E2E-PERF-02** 20 distinct cases submitted concurrently: all 201, unique application ids, assignment spread over both officers
- **E2E-PERF-03** outbox drains: 20 fresh cases are fully delivered within 90 s
- **E2E-WF-01** notice path: ISSUE_NOTICE -> RECORD_NOTICE_SERVICE -> CANCEL_RECORD ends CANCELLED with ID deactivation queued
- **E2E-WF-08** REJECT clears the case, closes it and queues the rejection notification
- **E2E-WF-11** reversal: ED_APPROVE reactivates and closes; ED_APPROVE_REREG waits for re-registration

### I. Security (36 automated test methods)
- **E2E-ADM-01** admin-only endpoints refuse every other role and anonymous callers
- **E2E-DB-09** KNOWN DEFECT: no NIN/AIN value may appear in the service log (Hibernate JDBC error logger prints the unique-key detail)
- **E2E-DOC-06** stored file name is sanitised: path separators cannot survive
- **E2E-DOC-07** a staged (unattached) document can be downloaded only by its uploader
- **E2E-DOC-08** an attached document follows case visibility: assignee, reporter and oversight roles read it, unrelated roles get 404
- **E2E-DOC-11** KNOWN DEFECT: a document uploaded by user A can be attached to a case by user B (uploader not checked)
- **E2E-Q-01** /me returns identity and roles of the caller, per user
- **E2E-Q-03** identifiers are masked in lists and the full value is shown only in the detail
- **E2E-Q-04** detail visibility: reporter, assignee, supervisor, admin, auditor see it; unrelated officer / district officer do not
- **E2E-Q-05** search scope: submitter and district officer cannot find cases of others; legal officers can (searchAll role)
- **E2E-Q-08** queue access: unknown queue and a queue the role does not own give 404
- **E2E-Q-10** /workflow exposes the active definition to any authenticated user and not to anonymous callers
- **E2E-REP-01** anonymous is 401; roles without report access are 403
- **E2E-SEC-01** health endpoint is public and shows no component details
- **E2E-SEC-02** prometheus needs the admin role: 401 anonymous, 403 submitter, 200 admin
- **E2E-SEC-03** <param> is not exposed even to an administrator
- **E2E-SEC-04** GET <param> without a token is 401
- **E2E-SEC-05** POST/PUT <param> without a token is 401
- **E2E-SEC-06** malformed, tampered and unsigned tokens are rejected with 401
- **E2E-SEC-07** API responses carry the security headers and a correlation id
- **E2E-SEC-08** CORS allows the configured origin only
- **E2E-SEC-09** role checks: non-admin roles cannot use admin APIs, wrong roles cannot submit or act
- **E2E-SEC-10** a user who is not assignee, owner, reporter and has no search-all role gets 404
- **E2E-SEC-11** SQL-injection strings are treated as data (search and create)
- **E2E-SEC-12** stored script content is returned as inert JSON data (no sanitising, JSON content type, nosniff)
- **E2E-SEC-13** mass assignment: server-controlled fields in the create body are ignored
- **E2E-SEC-14** path traversal: file names are sanitised and ids are not used as paths
- **E2E-SEC-15** error responses leak no stack traces or class names
- **E2E-SEC-16** search results mask the identifier, detail returns it in full only to permitted users
- **E2E-SEC-17** reference data and workflow responses contain no secrets
- **E2E-SEC-18** a 13 MB upload is refused before it reaches the application (no 5xx)
- **E2E-WF-13** REQUEST_REVERSAL needs the REVERSAL document and a comment
- **E2E-WF-14** roles: submitter, other legal officer, district officer, director and auditor cannot act on a case they do not own
- **E2E-WF-15** supervisor may act on a case assigned to someone else only if the action is not assignee-bound; ADMIN cannot perform business actions
- **E2E-WF-16** system actions and unknown actions cannot be invoked through the API
- **E2E-WF-26** event log is append-only at database level (UPDATE and DELETE rejected)

### J. Performance / reliability (11 automated test methods)
- **E2E-ASY-04** timer action is not repeated: exactly one AUTO_EXPIRY_180 event per case
- **E2E-FLT-01** database outage: overall health goes DOWN, API answers with a server error (not a hang or 2xx), full recovery without restarting the service, data intact
- **E2E-INT-15** concurrency: 8 simultaneous submissions for one NIN create exactly one case
- **E2E-INT-16** concurrency: 6 simultaneous replays of one Idempotency-Key yield one case and no server error
- **E2E-PERF-01** 40 concurrent reads (queues, search, detail) from 10 parallel callers: no errors, p95 under 3 s
- **E2E-PERF-02** 20 distinct cases submitted concurrently: all 201, unique application ids, assignment spread over both officers
- **E2E-PERF-03** outbox drains: 20 fresh cases are fully delivered within 90 s
- **E2E-SEC-18** a 13 MB upload is refused before it reaches the application (no 5xx)
- **E2E-WF-19** optimistic locking: stale expectedVersion gives 409 STALE_VERSION and leaves the case untouched
- **E2E-WF-21** concurrency: two actions racing on the same version, exactly one wins
- **E2E-WF-22** concurrency: ten identical actions without expectedVersion never corrupt state (one transition, others refused)

### K. Fault injection (3 automated test methods)
- **E2E-FLT-01** database outage: overall health goes DOWN, API answers with a server error (not a hang or 2xx), full recovery without restarting the service, data intact
- **E2E-FLT-02** identity provider outage: already-issued tokens keep working or are refused cleanly; never a 5xx stack trace; recovery after restart
- **E2E-FLT-03** outbox survives a database restart: queued rows are delivered afterwards, none lost or duplicated

### L. Configuration / deployment (5 automated test methods)
- **E2E-DB-01** the schema was built by the db_scripts (no Flyway): database and schema cancellation, 8 tables, reference data and workflow v1 seeded
- **E2E-DB-04** event table is partitioned and future partitions exist (timer job maintains 12 months ahead)
- **E2E-INT-19** reference-data driven rules: DOB_MANDATORY setting changes behaviour without a restart
- **E2E-REP-02** permitted roles get 503 REPORTS_DISABLED when reports are off, or 404 for an unlisted dashboard when on; never a token for an unlisted dashboard
- **E2E-SEC-01** health endpoint is public and shows no component details

## 3. Scenarios identified but NOT automated
| ID | Scenario | Status / reason | How to cover |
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

## 4. Categories with thin or no coverage (honest view)
- **G Integration**: no test method is tagged G because every real integration is a stub; the real dependencies that are exercised (PostgreSQL, Keycloak, nginx) appear throughout instead.
- **K Fault injection**: PostgreSQL stop/restart and Keycloak stop only (3 tests). Superset, disk-full, slow dependency and network partition scenarios were not run.
- **J Performance**: smoke level only (40 reads, 20 parallel submissions); this is not a load test.
