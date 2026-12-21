# 04 Business workflow inventory

> Generated 2026-12-21 by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `8291ecf`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.

Source: the **active workflow definition read from the running service** (`GET /api/v1/workflow`), not from the design documents. Roles (7): AUDITOR, SYSTEM_ADMIN, LEGAL_OFFICER, DISTRICT_OFFICER, LEGAL_SUPERVISOR, EXECUTIVE_DIRECTOR, STOPLIST_SUBMITTER. Statuses (16), stages (7: NOTICE, INTERVIEW, DISTRICT_REVIEW, ESCALATION, REVERSAL, REJECTION, CANCELLATION), queues (11), actions (25).

## 1. Business workflows
| # | Workflow | Path | Automated by |
|---|---|---|---|
| W1 | Stop-list submission | submit -> `STOP_LISTED` -> auto `REVIEW` -> `UNDER_REVIEW` (+ round-robin assignment, outbox) | INT-01..19 |
| W2 | Notice to cancel | `ISSUE_NOTICE` -> `RECORD_NOTICE_SERVICE` -> `CANCEL_RECORD` (-> `CANCELLED`) or `CLEAR_NOTICE` (-> `CLEARED`); `KEEP_PENDING_NOTICE` | WF-01, WF-02, WF-29 |
| W3 | Interview | `FLAG_INTERVIEW` -> `RECORD_INTERVIEW` -> `CLEAR_FLAG` (-> `CLEARED`) / `KEEP_PENDING_INTERVIEW` / `ISSUE_NOTICE` | WF-03, WF-04 |
| W4 | District review | `FORWARD_DISTRICT` -> district officer `SUBMIT_TO_LEGAL` -> legal continues | WF-05, WF-06 |
| W5 | Escalation | `ESCALATE` -> `CANCEL_DEFECT` / `CANCEL_ALIEN` / `FORWARD_DISTRICT` / `FLAG_INTERVIEW` | WF-07, WF-09 |
| W6 | Rejection | `REJECT` -> `CLEARED` | WF-08 |
| W7 | Reversal | `REQUEST_REVERSAL` -> `ED_APPROVE` (-> `REVERSAL_APPROVED`) / `ED_APPROVE_REREG` (-> `RE_REGISTRATION_PENDING`) / `ED_REJECT` (-> `REVERSAL_REJECTED`) | WF-11, WF-12, WF-13 |
| W8 | Timers | interview expiry `AUTO_EXPIRY_30` -> `NOTICE_ISSUED`; notice expiry `AUTO_EXPIRY_180` -> `AUTO_CANCELLED` | ASY-01..04 |
| W9 | Reassignment | `ADMIN_REASSIGN` | WF-25 |
| W10 | Re-registration outcome | `REREG_APPROVED` / `REREG_REJECTED` (system actions) | **not testable: nothing triggers them** |
| W11 | Workflow administration | validate, draft, copy, publish, case pinning | ADM-02..06 |

## 2. Action catalogue with execution evidence
"Executed events" = rows in `cs_case_event` left by E2E cases (cases are deleted by the cleanup, the append-only events stay). Cumulative over all development runs on 2026-12-21; it proves the transition happened, not how often per run (evidence file: `docs/evidence/executed_transitions.txt`).

| Action | Roles | From statuses | To | Executed events | E2E classes referencing it |
|---|---|---|---|---|---|
| REVIEW | SYSTEM | STOP_LISTED | UNDER_REVIEW | 568 | IntakeE2E, WorkflowPathsE2E |
| ISSUE_NOTICE | LEGAL_OFFICER, LEGAL_SUPERVISOR | UNDER_REVIEW, INTERVIEW_SCHEDULED, INTERVIEW_PENDING, DISTRICT_REVIEW_COMPLETED, ESCALATED | NOTICE_ISSUED | 64 | QueryE2E, SecurityE2E, WorkflowPathsE2E, Flow (helper) |
| FLAG_INTERVIEW | LEGAL_OFFICER, LEGAL_SUPERVISOR | UNDER_REVIEW, DISTRICT_REVIEW_COMPLETED, ESCALATED | INTERVIEW_SCHEDULED | 29 | WorkflowPathsE2E, Flow (helper) |
| FORWARD_DISTRICT | LEGAL_OFFICER, LEGAL_SUPERVISOR | UNDER_REVIEW, ESCALATED | DISTRICT_REVIEW | 22 | LaterFeaturesE2E, WorkflowPathsE2E, Flow (helper) |
| SUBMIT_TO_LEGAL | DISTRICT_OFFICER | DISTRICT_REVIEW | DISTRICT_REVIEW_COMPLETED | 5 | DocumentE2E, LaterFeaturesE2E, WorkflowPathsE2E, Flow (helper) |
| ESCALATE | LEGAL_OFFICER | UNDER_REVIEW, DISTRICT_REVIEW_COMPLETED | ESCALATED | 31 | DbIntegrityE2E, LaterFeaturesE2E, WorkflowPathsE2E, Flow (helper) |
| CANCEL_ALIEN | LEGAL_OFFICER, LEGAL_SUPERVISOR | UNDER_REVIEW, ESCALATED | CANCELLED | 5 | WorkflowPathsE2E, Flow (helper) |
| CANCEL_DEFECT | LEGAL_OFFICER, LEGAL_SUPERVISOR | UNDER_REVIEW, ESCALATED | CANCELLED | 5 | WorkflowPathsE2E, Flow (helper) |
| REJECT | LEGAL_OFFICER, LEGAL_SUPERVISOR | UNDER_REVIEW, DISTRICT_REVIEW_COMPLETED, ESCALATED | CLEARED | 28 | AdminE2E, AsyncE2E, QueryE2E, WorkflowPathsE2E, Flow (helper) |
| RECORD_NOTICE_SERVICE | LEGAL_OFFICER, LEGAL_SUPERVISOR | NOTICE_ISSUED, NOTICE_PENDING | $SAME | 45 | WorkflowPathsE2E, Flow (helper) |
| RECORD_INTERVIEW | LEGAL_OFFICER, LEGAL_SUPERVISOR | INTERVIEW_SCHEDULED, INTERVIEW_PENDING | $SAME | 12 | AsyncE2E, WorkflowPathsE2E, Flow (helper) |
| KEEP_PENDING_NOTICE | LEGAL_OFFICER, LEGAL_SUPERVISOR | NOTICE_ISSUED | NOTICE_PENDING | 4 | WorkflowPathsE2E |
| KEEP_PENDING_INTERVIEW | LEGAL_OFFICER, LEGAL_SUPERVISOR | INTERVIEW_SCHEDULED | INTERVIEW_PENDING | 5 | WorkflowPathsE2E |
| CLEAR_FLAG | LEGAL_OFFICER, LEGAL_SUPERVISOR | INTERVIEW_SCHEDULED, INTERVIEW_PENDING | CLEARED | 7 | AsyncE2E, WorkflowPathsE2E |
| CLEAR_NOTICE | LEGAL_OFFICER, LEGAL_SUPERVISOR | NOTICE_ISSUED, NOTICE_PENDING | CLEARED | 7 | WorkflowPathsE2E |
| CANCEL_RECORD | LEGAL_OFFICER, LEGAL_SUPERVISOR | NOTICE_ISSUED, NOTICE_PENDING | CANCELLED | 36 | WorkflowPathsE2E, Flow (helper) |
| AUTO_EXPIRY_180 | SYSTEM | NOTICE_ISSUED, NOTICE_PENDING | AUTO_CANCELLED | 4 | AsyncE2E, WorkflowPathsE2E |
| AUTO_EXPIRY_30 | SYSTEM | INTERVIEW_SCHEDULED, INTERVIEW_PENDING | NOTICE_ISSUED | 2 | AsyncE2E, WorkflowPathsE2E |
| REQUEST_REVERSAL | LEGAL_OFFICER | CANCELLED, AUTO_CANCELLED | REVERSAL_PENDING | 19 | WorkflowPathsE2E, Flow (helper) |
| ED_APPROVE | EXECUTIVE_DIRECTOR | REVERSAL_PENDING | REVERSAL_APPROVED | 5 | WorkflowPathsE2E |
| ED_APPROVE_REREG | EXECUTIVE_DIRECTOR | REVERSAL_PENDING | RE_REGISTRATION_PENDING | 4 | WorkflowPathsE2E |
| ED_REJECT | EXECUTIVE_DIRECTOR | REVERSAL_PENDING | REVERSAL_REJECTED | 4 | WorkflowPathsE2E |
| REREG_APPROVED | SYSTEM | RE_REGISTRATION_PENDING | REVERSAL_APPROVED | 0 | WorkflowPathsE2E |
| REREG_REJECTED | SYSTEM | RE_REGISTRATION_PENDING | $SAME | 0 | WorkflowPathsE2E |
| ADMIN_REASSIGN | SYSTEM_ADMIN | * | $SAME | 4 | WorkflowPathsE2E |

- Actions executed successfully at least once: **23 of 25**.
- Not executed: **REREG_APPROVED, REREG_REJECTED**. `REREG_APPROVED` and `REREG_REJECTED` are system actions without any API, timer or integration that triggers them (the validator itself warns: "Status RE_REGISTRATION_PENDING can only be left by system actions that no timer triggers"). `KEEP_PENDING_NOTICE` is covered by E2E-WF-29 added after the evidence snapshot was taken, so the snapshot does not show it; guard failure for it is shown by WF-10.
- Statuses never reached in the evidence snapshot: none (`NOTICE_PENDING` is reached by E2E-WF-29).

## 3. Guards and rules found in the definition and asserted
`CANCEL_ALIEN` needs `idType == AIN` (WF-09); `CANCEL_RECORD`, `CLEAR_NOTICE`, `KEEP_PENDING_NOTICE` need NOTICE stage data `served` (WF-10); `ISSUE_NOTICE` / `CLEAR_FLAG` / `KEEP_PENDING_INTERVIEW` need INTERVIEW stage notes (WF-10); `ED_APPROVE_REREG` needs `reRegistrationRequired` (WF-11); mandatory documents per action: `SUBMIT_TO_LEGAL` (DISTRICT), `RECORD_INTERVIEW` (INTERVIEW), `REQUEST_REVERSAL` (REVERSAL) (WF-06, WF-13, DOC-10); comment required for `SUBMIT_TO_LEGAL`, `ED_REJECT`, `REQUEST_REVERSAL`, `ADMIN_REASSIGN`. NOTICE and REREGISTRATION document categories exist but no action requires them.

## 4. Business-logic points that may be wrong (highlighted, not encoded as truth)
1. Only `CLEARED` and `REVERSAL_APPROVED` close a case, so a `CANCELLED`, `AUTO_CANCELLED` or `REVERSAL_REJECTED` case stays "open" and blocks any new stop-listing of that NIN/AIN (E2E-WF-28 records the behaviour). If cancelled IDs should be re-listable after reversal rejection, the terminal set is wrong.
2. A supervisor cannot act on an officer's case (WF-15 observed 403) while all legal officers can search every case (Q-05) and read any attached document (DOC-08 observed 200). Confirm the intended segregation.
3. Idempotent replay returns the first outcome even when the new body differs (INT-14).
