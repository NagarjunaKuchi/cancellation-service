# 01 Repository analysis report - cancellation-service

> Generated 2026-12-21 by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `8291ecf`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.

## 1. What was analysed
Repository `NagarjunaKuchi/cancellation-service` (HEAD `8291ecf`), plus the sibling repositories needed to run it: `cancellation-design` (docs + `deploy/` Docker Compose) and `cancellation-ui` (Angular). Only `cancellation-service` was analysed for test design; the UI was used only as the browser-facing proxy. The MVS repositories mentioned in earlier work are reference material and were not tested.

## 2. Service at a glance (measured)
| Item | Value |
|---|---|
| Language / runtime | Java 21, Spring Boot 4.x (starter-parent), Maven |
| Main source files | 74 `.java`, about 2,938 lines |
| Controllers / REST endpoints | 4 controllers, 18 endpoints (see 03) |
| Persistence | PostgreSQL 16, Spring Data JPA, `ddl-auto: validate`, schema built by hand-run scripts (`db_scripts/nira_cancellation`, no Flyway) |
| Tables | 9 `CREATE TABLE` in V1 (case, case event [partitioned], stage record, document, outbox, workflow config, reference data, ...) |
| Security | Keycloak JWT resource server, role-mapped; actuator restricted |
| Messaging | none (no Kafka/AMQP). Asynchrony = transactional outbox + scheduled timers |
| Existing automated tests | 3 classes, 27 `@Test` annotations found; **25 executed and passed** in this assessment (7 unit `WorkflowValidatorTest`, 13 `WorkflowIT`, 5 `ApiSecurityIT`). The ITs skip unless `CS_TEST_DB_URL` is set and need `-Duser.timezone=UTC` with this Postgres image. Difference of 2 between 27 annotations and 25 executions was not investigated |
| E2E suite added | `e2e/` (separate Maven project): 21 Java files, about 2208 lines, 129 test methods |

## 3. Package map
| Package | Files | Role |
|---|---|---|
| common | 4 | ApiException, error handling, correlation id, clock, JSON helpers |
| domain | 10 | JPA entities |
| dto | 1 | API records |
| integration | 5 | identity lookup, lifecycle hooks, notifier: STUB implementations only |
| repository | 10 | Spring Data repositories |
| scheduler | 1 | outbox poller / timer trigger |
| security | 5 | Keycloak JWT resource server, role mapping, actor resolver |
| service | 27 | service interfaces + implementations (all business logic) |
| storage | 2 | local file object store |
| web | 5 | controllers: Case, Document, Report, Workflow, WebConfig |
| workflow | 3 | workflow definition model, validator, loader |

## 4. Modules analysed
11 main packages (above), the database scripts (`db_scripts/nira_cancellation`), the workflow seed (`dml/cancellation-cs_workflow_config.sql`), `application.yml`, `Dockerfile`, and the deployment compose stack in `cancellation-design/deploy`.

## 5. Key behaviours discovered by reading and by running
- **Create case** is one transaction: validation, identity lookup (stub), duplicate check (unique partial index `uq_cs_case_open_id`), mandatory SUBMISSION documents, round-robin assignment, event `SUBMIT`, automatic `REVIEW`, outbox rows.
- **Actions** run under a pessimistic lock with optional `expectedVersion`; every transition is an append-only event.
- **Workflow is data**: versioned JSON in `cs_workflow_config`; cases are pinned to the version they were created under; the active definition is cached for about 5 s.
- **Timers**: `cancellation.timers.cron` (default every 5 min), advisory lock, per-case `REQUIRES_NEW`.
- **Outbox**: `SKIP LOCKED`, batch 20, 8 attempts with exponential backoff; kinds HOOK / NOTIFY. Integrations are stubs (`INTEGRATION_MODE=stub`; any other mode refuses to start).
- **Terminal statuses** are only `CLEARED` and `REVERSAL_APPROVED`; `CANCELLED`, `AUTO_CANCELLED` and `REVERSAL_REJECTED` keep the case open (see risk R-01 in 10).

## 6. Existing test coverage vs. this assessment
The existing tests cover the workflow validator, workflow transitions against a real database (own schema) and Spring Security rules. They do not exercise the running stack, Keycloak tokens, nginx proxy, file upload, timers via the scheduler, outbox delivery, concurrency over HTTP or fault behaviour. The E2E suite fills those areas. **No existing test was changed or deleted.**

## 7. What was not analysed
The Angular UI (no browser E2E was written), Superset dashboards content, Keycloak realm design beyond the users used, and the Windows PowerShell launchers (not executable in the Linux sandbox).
