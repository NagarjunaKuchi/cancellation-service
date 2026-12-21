# E2E test documentation - index

> Generated 2026-12-21 by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `8291ecf`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.

| # | Artifact | File |
|---|---|---|
| 1 | Repository analysis report | `01-repository-analysis-report.md` |
| 2 | Architecture and dependency report | `02-architecture-and-dependency-report.md` |
| 3 | API inventory | `03-api-inventory.md` |
| 4 | Business workflow inventory | `04-business-workflow-inventory.md` |
| 5 | Comprehensive test scenario document | `05-test-scenarios.md` |
| 6 | Detailed test case document | `06-detailed-test-cases.md`, sheet *Test cases* in `NIRA_Cancellation_E2E_Test_Catalog.xlsx` |
| 7 | Traceability matrix | `07-traceability-matrix.md`, sheets *Traceability* in the workbook |
| 8 | Executable test suite | `../src/test/java/.../e2e/`, run with `mvn test` (see `../README.md`) |
| 9 | Test execution report (incl. final quantitative assessment) | `09-test-execution-report.md`, raw results in `evidence/surefire/` |
| 10 | Defect and risk report | `10-defect-and-risk-report.md` |
| 11 | Missing functionality and testability gaps | `11-missing-functionality-and-testability-gaps.md` |
| 12 | Test execution README | `../README.md` |

Headline (full table in 09): 129 automated test methods, 154 executions, 151 passed, 3 failed (the 3 known-defect tests), 0 skipped; 15 scenarios not automated.
`catalog.json` is the machine-readable catalogue the documents are generated from; `evidence/` holds the raw material (surefire XML of each profile, workflow definition read from the running service, executed-transition counts).
