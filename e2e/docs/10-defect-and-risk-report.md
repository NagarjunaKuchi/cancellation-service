# 10 Defect and risk report

> Generated 2026-12-15 by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `6d20d8a`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.

Severity is my judgement. **Confirmed defects** have a failing automated test that asserts the correct behaviour. **Risks and observations** are behaviours that a test recorded or that were inferred; they may be intended and need a business or architecture decision. No production code was modified to make tests pass.

## 1. Confirmed defects
| ID | Severity | Description | Test | Impact | Suggested direction |
|---|---|---|---|---|---|
| D-01 | Medium | `UPLOAD_MAX_FILES` (10) is never enforced; a case was created with 12 files | E2E-INT-20 | Unbounded number of attachments per case/action; storage and review burden | Enforce the setting in case creation and action documents (not changed: instructions forbid editing production code to make tests pass) |
| D-02 | Medium | A staged document uploaded by user A can be attached to a case by user B (uploader is not checked on attach) | E2E-DOC-11 | Needs the document UUID (random), so exploitation is hard, but it breaks the ownership rule that download enforces | Check `uploaded_by == actor` when attaching |
| D-03 | Medium | The full NIN/AIN is written to the service log: Hibernate's JDBC error logger prints the unique-key detail `Key (id_type, id_value)=(NIN, ...)` on a duplicate submission, even after the service's own log line was fixed in `6d20d8a` | E2E-DB-09 | Personal identifier in logs | Not verified: lowering/disabling `org.hibernate.orm.jdbc.error` logging or catching the violation before it is logged |

## 2. Risks and observations
| ID | Rating | Description | Evidence | Suggested direction |
|---|---|---|---|---|
| R-01 | High (business) | CANCELLED, AUTO_CANCELLED and REVERSAL_REJECTED are not terminal, so those cases stay open and block any new stop-listing of the same NIN/AIN | E2E-WF-28 | Confirm with the client whether this is intended |
| R-02 | High (ops) | Readiness probe stays UP while the database is down (`/actuator/health/readiness` = 200); overall `/actuator/health` answered 503 once and did not answer within 5 s in the last run | E2E-FLT-01 | An orchestrator would keep routing traffic to an instance that cannot serve; include the DB in the readiness group |
| R-03 | Medium | The workflow validator accepts a definition with no queues; publishing it would leave nobody able to work cases. Few safeguards exist for publishing (a mistake in config can break all cases) | E2E-ADM-04b | Add validator rules (queues for every non-terminal status, reachability) and a dry-run against existing cases |
| R-04 | Medium | Outbox rows that exhaust 8 attempts become DEAD and nothing can re-drive them; this path could not be tested because the stubs never fail | - | Add a re-drive API/job and a failing adapter for tests |
| R-05 | Medium | No timeouts or retries on the Keycloak admin and Superset `RestClient`s; a slow dependency can hold request threads | - | Not executed (Superset is not configured); add timeouts and a fault test |
| R-06 | Low | All legal officers can search every case and read any attached document; a supervisor cannot act on a colleague's case (403) | E2E-Q-05, E2E-DOC-08, E2E-WF-15 | Confirm least-privilege intent |
| R-07 | Low | `GET /ref-data/{type}` has no role check (any authenticated user can read all reference data, including SETTING values such as T&C text) | E2E-ADM-07, E2E-SEC-17 | Restrict SETTING if values become sensitive |
| R-08 | Low | No foreign key from `cs_case_event` or `cs_outbox` to `cs_case`; events outlive deleted cases | E2E-DB-05 | Document as intended (append-only audit) or add a FK that cannot cascade |
| R-09 | Low | Idempotent replay ignores a different request body and returns the first result | E2E-INT-14 | Consider rejecting a changed payload for the same key |
| R-10 | Low | A request to `/cases/garbage%20id` (percent sign re-encoded by the HTTP client) answered 401 for an authenticated user; with a correctly encoded path the service returns 404. Root cause not investigated | E2E-Q-04 | Check which component (proxy or Spring Security firewall) answers 401 |
| R-11 | Low | A previously issued token keeps working while Keycloak is down (and until it expires, 900 s); there is no revocation check | E2E-FLT-02 | Normal for stateless JWT, but document it |
| R-12 | Info | A setting's value is stored in the reference-data `label`; an administrator who edits `meta.value` changes nothing | E2E-INT-19 | Document or add validation |
| R-13 | Info | After publishing a workflow the old definition may still be used for up to about 5 s (cache) | E2E-ADM-06 | Document |

## 3. Fixed earlier in this engagement (before the suite existed)
`db6d1bf` type-mismatch parameters answer 400; `44583d2` missing notification template is a validator warning; `fedebbc` length validation of contact/free-text fields answers 422 instead of a database error; `6d20d8a` the service no longer logs the database DETAIL line (D-03 shows another logger still does). E2E-INT-08 now guards the length validation.

## 4. Things I could not judge
Whether the business rules above are right; whether Superset, the real identity register or the notifier behave differently from the stubs; behaviour with more than one service instance; real-world volumes.
