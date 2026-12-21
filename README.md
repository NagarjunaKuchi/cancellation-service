# NIRA Cancellation Service

Config-driven case workflow service for NIN/AIN stop-listing and cancellation. Java 21, Spring Boot 4.2, PostgreSQL 16.

* The workflow (statuses, stages, actions, roles, guards, timers, queues, notifications) is data in `cs_workflow_config`, versioned and validated before publishing. A new review level (for example a Taluk officer) is a config change, not a schema or code change; see `WorkflowValidatorTest.newReviewLevelNeedsOnlyConfig`.
* Eight tables: `cs_case`, `cs_stage_record`, `cs_case_event` (append-only, monthly partitions), `cs_document`, `cs_assignment_cursor`, `cs_ref_data`, `cs_workflow_config` and `cs_outbox`.
* Reporting views `v_*` and the `cs_reporting` role are for Superset (see the deployment repo files).

## Code layout

Controllers hold no business logic; each request goes controller, service interface, implementation, Spring Data repository.

| Package | Content |
|---|---|
| `web` | REST controllers: bind the request, call one service, return a DTO. `@CurrentActor` injects the caller |
| `service` | Service interfaces (`CaseService`, `ActionService`, `QueueService`, `DocumentService`, `WorkflowAdminService`, ...) |
| `service.impl` | Implementations. `ActionServiceImpl` is the workflow engine: it reads the case's pinned workflow definition and applies an action |
| `repository` | Spring Data JPA repositories (derived queries, JPQL, Specifications; native SQL only for `SKIP LOCKED`, advisory locks and sequences) |
| `domain` | JPA entities; Hibernate validates them against the schema built by the db_scripts/nira_cancellation scripts at startup (`ddl-auto: validate`) |
| `dto` | Request and response records; entities never leave the service layer |
| `scheduler` | Triggers for the outbox and the timers; the work is in the services |
| `workflow`, `security`, `integration`, `storage`, `common` | Workflow definition model and validator, JWT/role mapping, outbound ports, document store port, error handling |

## Run locally

```bash
export DB_URL=jdbc:postgresql://localhost:5432/cancellation DB_USER=... DB_PASSWORD=...
export OIDC_ISSUER_URI=https://<keycloak>/realms/<realm>
export DIRECTORY_TYPE=static INTEGRATION_MODE=stub     # dev only; see "Not done yet"
mvn spring-boot:run
```

Tests: `mvn verify` runs unit tests; integration tests need PostgreSQL (`CS_TEST_DB_URL`, `CS_TEST_DB_USER`, `CS_TEST_DB_PASSWORD`) and are skipped when it is not set.

## Configuration

| Variable | Purpose |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_SCHEMA` | PostgreSQL (database `cancellation`, schema `cancellation`: the default of `DB_SCHEMA`) |
| `OIDC_ISSUER_URI` | Keycloak realm issuer (JWT validation) |
| `DIRECTORY_TYPE` | `keycloak` (admin API, service account) or `static` (dev) |
| `KEYCLOAK_URL`, `KEYCLOAK_REALM`, `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET` | service account for the user directory |
| `INTEGRATION_MODE` | `stub` logs and succeeds. No other mode exists yet, so startup fails without it |
| `DOCUMENT_PATH` | local document store |
| `CORS_ORIGINS` | allowed UI origins |

Secrets come from the environment or a secret store; none are committed.

## API

`/api/v1`: `GET /me`, `POST /cases`, `GET /cases?q=`, `GET /cases/{appId}`, `POST /cases/{appId}/actions`, `GET /queues`, `GET /queues/{code}/cases`, `POST /documents`, `GET /documents/{id}/content`, `GET /workflow`, `GET /ref-data/{type}`, and admin: `/admin/workflow/{validate,drafts,versions,{v}/publish,{v}/copy-to-draft}`, `PUT /admin/ref-data/{type}/{code}`.
Errors are RFC 7807 problem documents with a stable `code`. Health: `/actuator/health/{liveness,readiness}`; metrics: `/actuator/prometheus` (admin role).

## Not done yet (be aware)

* Real MOSIP / ID Repository / IDA / SMS / e-mail adapters: only the ports (`integration/Gateways`) and a log-only stub exist.
* Object storage adapter: local filesystem only (`ObjectStore` is the port).
* Keycloak directory adapter and the service-account permissions it needs are unverified against NIRA's realm.
* Docker image is untested (no Docker daemon in the build environment).
* No load, security or penetration testing has been done.
* Values marked `derived` in the workflow and `DUMMY` in reference data are working decisions, not client-confirmed.
