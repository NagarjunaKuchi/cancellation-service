# 02 Architecture and dependency report

> Generated 2026-12-15 by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `6d20d8a`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.

## 1. Runtime topology (Docker Compose, `cancellation-design/deploy`)
```
Browser --> ui (nginx, :4200) --/api/--> service (Spring Boot, :8080 inside, 18080 with E2E overlay)
                                          |--> postgres 16  (db: cancellation; separate db for superset)
                                          |--> keycloak 26  (JWKS for token validation; admin API for user directory)
                                          '--> superset 4.1.2 (guest tokens, only when REPORTS_ENABLED)
```
Seven compose services: postgres, keycloak, service, ui, superset, superset-init, reporting-login. The UI nginx proxies **only** `/api/`; actuator is reached on the service port directly (the E2E overlay publishes 18080 and postgres on 127.0.0.1:5433).

## 2. Layering inside the service
`web (controller)` -> `service (interface)` -> `service.impl` -> `repository (Spring Data)` -> PostgreSQL. Business logic lives only in `service.impl` (a rule given by the owner). Cross-cutting: `security` (JWT to roles to actor), `common` (ApiException, correlation id, RFC 7807 error mapping), `workflow` (definition model and validator), `integration` (stubs), `storage` (local files).

## 3. Dependencies and how each was exercised
| Dependency | Used for | Real or mocked in E2E | Notes |
|---|---|---|---|
| PostgreSQL 16 | all state | Real (container) | Direct JDBC from the tests to verify state; needs `-Duser.timezone=UTC` in the test JVM |
| Keycloak 26 | login and JWT | Real (container) | E2E uses a dedicated public client `cancellation-e2e` created by `scripts/setup-e2e.sh`; the shipped realm is untouched |
| nginx (ui) | proxy to /api | Real | All API tests go through it |
| Superset | embedded dashboards | Real container present, **dashboards not configured** | Only authorisation/configuration paths of `/reports/guest-token` are tested |
| National identity register | NIN/AIN lookup | **Stub** (service built-in) | Not testable as a real integration |
| Lifecycle hooks (deactivate/reactivate ID, set stop-listed) | HOOK outbox rows | **Stub** | Delivery state is verified; effect on a real system is not |
| Notifier (email/SMS) | NOTIFY outbox rows | **Stub** | Template existence only produces validator warnings |
| Object storage | documents | Local file store | Bytes verified by round trip and SHA-256 |
| Kafka / any broker | - | Not present | No messaging tests are possible or needed; the outbox is the asynchronous mechanism |

## 4. Data model (from V1)
Current state in `cs_case` (optimistic `version`), generic `cs_stage_record` (NOTICE, INTERVIEW, DISTRICT_REVIEW, ESCALATION, REVERSAL, REJECTION, CANCELLATION), append-only monthly-partitioned `cs_case_event` (trigger rejects UPDATE/DELETE), `cs_document`, `cs_outbox`, `cs_workflow_config`, `cs_ref_data`. Foreign keys exist only from `cs_case` to `cs_workflow_config`, and from `cs_stage_record` and `cs_document` to `cs_case`; **events and outbox have none** (tested as current behaviour, E2E-DB-05).

## 5. Concurrency and consistency mechanisms (all tested end to end)
Unique partial index for one open case per identifier (INT-12, INT-15, DB-02); idempotency-key unique index (INT-14, INT-16); pessimistic lock + `expectedVersion` (WF-19, WF-21, WF-22); `FOR UPDATE SKIP LOCKED` outbox and advisory-locked timers (ASY-01..07; a second service instance was **not** run).

## 6. Configuration surface relevant to testing
`CANCELLATION_TIMERS_CRON` (overlay sets every 10 s), `INTEGRATION_MODE=stub`, `REPORTS_ENABLED`, `REPORT_DASHBOARDS`, upload settings in reference data (`UPLOAD_MAX_MB`, `UPLOAD_MAX_FILES`, `UPLOAD_ALLOWED_TYPES`), `DOB_MANDATORY`, `DOB_MISMATCH_BLOCKS`, `APPLICATION_ID_PREFIX`. A setting's value is stored in the reference-data **label** (E2E-INT-19).

## 7. Observed architectural risks (details in 10)
No timeouts or retries on the Keycloak admin and Superset `RestClient`s; readiness probe does not include the database; no re-drive for DEAD outbox rows; no foreign keys on events/outbox; workflow publish has few safeguards.
