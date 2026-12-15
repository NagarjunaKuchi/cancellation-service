# NIRA Cancellation Service - end-to-end test suite

Black-box tests that drive the **running** stack over HTTP (through the UI's nginx proxy, with real Keycloak tokens) and verify persisted state with JDBC. Java 21, JUnit 5, REST Assured, AssertJ, Awaitility. It is a separate Maven project and does not change or replace the service's own tests in `../src/test`.

Documentation (analysis, scenarios, 123 test cases, traceability, execution report, defects, gaps) is in [`docs/`](docs/00-index.md).

> **Safety.** The suite creates and deletes data (`E2E...` identifiers), edits one reference setting temporarily, publishes one workflow version, and - in the `fault` profile - **stops containers**. Run it only against a throw-away local stack. Never point it at a shared, staging or production environment.

## 1. What is real and what is not
Real: nginx, Spring Boot service, PostgreSQL 16, Keycloak 26 (tokens). Stubbed inside the service by design: national-identity lookup, lifecycle hooks, notifications. Not covered: browser UI, TLS, load. Details in `docs/05-test-scenarios.md` section 3.

## 2. Prerequisites
Java 21, Maven 3.9+, Docker with Compose v2, and the stack from `cancellation-design/deploy` running healthy.

## 3. One-time setup
```bash
# 1. start the stack with the E2E overlay (publishes service on 127.0.0.1:18080 and postgres on 127.0.0.1:5433, timers every 10 s)
cd cancellation-design/deploy
docker compose -f docker-compose.yml -f ../../cancellation-service/e2e/docker-compose.e2e.yml up -d --wait

# 2. create the test client in Keycloak (public client "cancellation-e2e", direct grants on; the shipped realm is not changed)
../../cancellation-service/e2e/scripts/setup-e2e.sh
```
Adjust the `-f` path to wherever you cloned the repositories. If you build images locally, add your own override file as an extra `-f`.

## 4. Configuration (environment variables)
| Variable | Default | Meaning |
|---|---|---|
| `E2E_USER_PASSWORD` | **required** | password of the demo users (`DEMO_USER_PASSWORD` in `deploy/.env`) |
| `E2E_DB_PASSWORD` | **required** | database password (`DB_PASSWORD` in `deploy/.env`) |
| `E2E_BASE_URL` | `http://localhost:4200/api/v1` | API through the UI proxy |
| `E2E_ROOT_URL` | `http://localhost:4200` | proxy root |
| `E2E_SERVICE_URL` | `http://localhost:18080` | direct service port (actuator tests) |
| `E2E_TOKEN_URL` | `http://localhost:8081/realms/nira/protocol/openid-connect/token` | Keycloak token endpoint |
| `E2E_CLIENT_ID` | `cancellation-e2e` | Keycloak client created by `setup-e2e.sh` |
| `E2E_DB_URL` / `E2E_DB_USER` | `jdbc:postgresql://127.0.0.1:5433/cancellation` / `cancellation` | verification connection |
| `E2E_COMPOSE_DIR` | empty | path of `cancellation-design/deploy`; needed by `fault` tests and the log check |
| `E2E_KEEP_DATA` | unset | `true` keeps test data after the run (for debugging) |

Passwords are read from the environment only; nothing secret is stored in the repository. Example: `set -a; . ../../cancellation-design/deploy/.env; set +a; export E2E_USER_PASSWORD=$DEMO_USER_PASSWORD E2E_DB_PASSWORD=$DB_PASSWORD`.

## 5. Running
```bash
cd cancellation-service/e2e
mvn test                                                     # default profile: everything except defect, fault, perf  (~2 min)
mvn test -Dtest=WorkflowPathsE2E                             # one class
mvn test -Dtest='IntakeE2E#happyPathNin'                     # one method
mvn test -De2e.groups=security -De2e.excludedGroups=none     # one tag (workflow, security, documents, query, async, admin, reports, db, functional)
mvn test -De2e.groups=defect -De2e.excludedGroups=none       # known defects: EXPECTED TO FAIL until fixed
mvn test -De2e.groups=perf   -De2e.excludedGroups=none       # performance smoke
mvn test -De2e.groups=fault  -De2e.excludedGroups=none       # stops/starts postgres and keycloak (needs E2E_COMPOSE_DIR)
```
The surefire JVM is pinned to UTC (`-Duser.timezone=UTC`); without it the PostgreSQL 16 image rejects the JDBC session time zone.

## 6. Reports
Surefire XML/TXT in `target/surefire-reports/` (per-class output with the `OBSERVATION` / `PERF` lines is in `*-output.txt`). Every test has an ID `E2E-<AREA>-<nn>` in its `@DisplayName`; the same IDs are used in `docs/`. To rebuild the catalogue and documents from fresh results:
```bash
python3 tools/build_catalog.py . <dir with default/ defect/ perf/ fault/ subfolders of TEST-*.xml>
python3 tools/build_docs.py .
python3 tools/build_xlsx.py .
```

## 7. Test data and cleanup
All identifiers are random and prefixed `E2EN` / `E2EA`; uploaded files are `e2e-*`. At the end of the plan `CleanupListener` deletes those cases, stage records, outbox rows and documents, plus the `E_TYPE_TEST` reference type. `cs_case_event` is append-only (a trigger rejects DELETE), so events of deleted test cases remain by design. Pre-existing data is never touched.

## 8. Layout
`src/test/java/.../e2e/*E2E.java` suites; `support/` = `Config`, `Users` (token cache), `Api` (REST Assured), `Db` (JDBC), `Flow` (drives a case through the workflow as its assignee), `TestData`, `BaseE2E`, `CleanupListener`. `docker-compose.e2e.yml` overlay, `scripts/setup-e2e.sh`, `tools/` documentation generators, `docs/` deliverables.

## 9. Adding a test
Pick the next free ID in the area, put it first in `@DisplayName`, add `@Tag` for the profile (`defect` for a test that is expected to fail, `fault`, `perf`), add one line to `tools/docdata.py` (types, priority, expectations), then rerun the three generators. `build_docs.py` stops if a test has no expectation line or an ID is duplicated.

## 10. CI (untested example)
```yaml
# .github/workflows/e2e.yml  - NOT run by this assessment; adapt and verify before relying on it
jobs:
  e2e:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4          # check out cancellation-service, cancellation-design and cancellation-ui side by side
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '21' }
      - run: cd cancellation-design/deploy && docker compose -f docker-compose.yml -f ../../cancellation-service/e2e/docker-compose.e2e.yml up -d --build --wait
      - run: cancellation-service/e2e/scripts/setup-e2e.sh   # run from deploy/
      - run: cd cancellation-service/e2e && mvn -B test
        env: { E2E_USER_PASSWORD: '${{ secrets.E2E_USER_PASSWORD }}', E2E_DB_PASSWORD: '${{ secrets.E2E_DB_PASSWORD }}' }
      - uses: actions/upload-artifact@v4
        if: always()
        with: { name: surefire, path: cancellation-service/e2e/target/surefire-reports }
```

## 11. Troubleshooting
`invalid value for parameter "TimeZone"` - run through Maven (UTC is set in the pom) or add `-Duser.timezone=UTC`. `Cannot get token ... 401` - run `setup-e2e.sh`, check `E2E_USER_PASSWORD`. Async tests time out - the overlay's 10 s timer cron is not applied (`CANCELLATION_TIMERS_CRON`). `E2E-INT-20`, `E2E-DOC-11`, `E2E-DB-09` failing in the `defect` profile is expected.
