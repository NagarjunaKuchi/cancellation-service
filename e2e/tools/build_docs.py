#!/usr/bin/env python3
"""Generates the E2E documentation set from catalog.json (code + surefire results), docdata.py and the evidence files.
Run:  python3 tools/build_catalog.py . <results> && python3 tools/build_docs.py .      (from the e2e directory)"""
import json, os, re, sys, glob, datetime
sys.path.insert(0, os.path.dirname(__file__))
import docdata
E = sys.argv[1] if len(sys.argv) > 1 else '.'
D = os.path.join(E, 'docs')
cat = json.load(open(os.path.join(D, 'catalog.json')))
byid = {c['id']: c for c in cat}
TODAY = datetime.date.today().isoformat()

# ---------------------------------------------------------------- expectations / classification
EXP = {}
for l in docdata.EXPECT.strip().splitlines():
    p = [x.strip() for x in l.split('|')]
    assert len(p) == 7, l
    EXP[p[0]] = dict(types=p[1], prio=p[2], api=p[3], http=p[4], db=p[5], ev=p[6])
assert set(EXP) == set(byid)
TYPE = {'A': 'Functional', 'B': 'Positive', 'C': 'Negative', 'D': 'Boundary', 'E': 'API', 'F': 'Database', 'G': 'Integration', 'H': 'Messaging / event-driven',
        'I': 'Security', 'J': 'Performance / reliability', 'K': 'Fault injection', 'L': 'Configuration / deployment'}
MODULE = {'INT': 'Case intake', 'SEC': 'Security', 'DOC': 'Documents', 'WF': 'Workflow actions', 'Q': 'Search and queues', 'ASY': 'Timers and outbox',
          'ADM': 'Administration', 'REP': 'Reports', 'DB': 'Database integrity', 'FLT': 'Resilience', 'PERF': 'Performance smoke', 'GAP': 'Later features (BRD gap fixes)'}
def mod(i): return MODULE[i.split('-')[1]]

def profile_of(c):
    t = set(c['tags'])
    if 'defect' in t: return 'defect'
    if 'fault' in t: return 'fault'
    if 'perf' in t: return 'perf'
    return 'default'

def result(c):
    prof = profile_of(c)
    o = c['outcomes'].get(prof)
    if not o: return 'NOT RUN'
    n = o['pass_'] + o['fail'] + o['error'] + o['skipped']
    if o['fail'] or o['error']: return 'FAIL (known defect)' if prof == 'defect' else 'FAIL'
    if o['skipped'] and not o['pass_']: return 'SKIPPED'
    return 'PASS'
def execs(c):
    o = c['outcomes'].get(profile_of(c), {}); return sum(o.values()) if o else 0

# ---------------------------------------------------------------- numbers (all computed)
tot = dict(methods=len(cat), executions=0, passed=0, failed=0, skipped=0)
prof_tot = {}
for p in ('default', 'defect', 'perf', 'fault'):
    t = dict(methods=0, executions=0, passed=0, failed=0, skipped=0)
    for c in cat:
        if profile_of(c) != p: continue
        o = c['outcomes'].get(p, {}); t['methods'] += 1
        t['executions'] += sum(o.values()); t['passed'] += o.get('pass_', 0); t['failed'] += o.get('fail', 0) + o.get('error', 0); t['skipped'] += o.get('skipped', 0)
    prof_tot[p] = t
    for k in ('executions', 'passed', 'failed', 'skipped'): tot[k] += t[k]
by_prio = {}
for c in cat: by_prio[EXP[c['id']]['prio']] = by_prio.get(EXP[c['id']]['prio'], 0) + 1
by_mod = {}
for c in cat:
    m = mod(c['id']); r = by_mod.setdefault(m, dict(methods=0, executions=0, passed=0, failed=0))
    r['methods'] += 1; r['executions'] += execs(c)
    o = c['outcomes'].get(profile_of(c), {}); r['passed'] += o.get('pass_', 0); r['failed'] += o.get('fail', 0) + o.get('error', 0)

wf = json.load(open(os.path.join(D, 'evidence/workflow_inventory.json')))
ev_actions, ev_status, ev_cases = {}, {}, None
sect = None
for line in open(os.path.join(D, 'evidence/executed_transitions.txt')):
    line = line.strip()
    if line.startswith('## '): sect = line[3:].split('|')[0]; continue
    if not line or line.startswith('#'): continue
    if sect == 'action': a, n = line.split('|'); ev_actions[a] = int(n)
    elif sect == 'to_status': a, n = line.split('|'); ev_status[a] = int(n)
    elif sect == 'distinct_cases': ev_cases = int(line)
actions = [a['code'] for a in wf['actions']]
act_exec = [a for a in actions if ev_actions.get(a)]
act_not = [a for a in actions if not ev_actions.get(a)]
stat_not = [s for s in wf['statuses'] if not ev_status.get(s)]
# actions that the E2E source references at all
src_text = {os.path.basename(f): open(f, encoding='utf-8').read() for f in glob.glob(os.path.join(E, 'src/test/java/ug/go/nira/cancellation/e2e/**/*.java'), recursive=True)}
def act_refs(a): return sorted(k[:-5] for k, v in src_text.items() if k.endswith('E2E.java') and ('"%s"' % a) in v) + (['Flow (helper)'] if ('"%s"' % a) in src_text.get('Flow.java', '') else [])
loc = sum(v.count('\n') for v in src_text.values())

def w(name, text):
    open(os.path.join(D, name), 'w', encoding='utf-8').write(text.strip() + '\n'); print('wrote', name)
def table(head, rows):
    out = ['| ' + ' | '.join(head) + ' |', '|' + '|'.join('---' for _ in head) + '|']
    for r in rows: out.append('| ' + ' | '.join(str(x).replace('|', '\\|').replace('\n', ' ') for x in r) + ' |')
    return '\n'.join(out)

HEADER = f"""> Generated {TODAY} by `e2e/tools/build_docs.py` from the test sources and the surefire results of the runs described in `09-test-execution-report.md`.
> Environment: local Docker Compose sandbox (service built from commit `8291ecf`), **not** a shared, staging or production environment. Working decisions in the design are **not client-confirmed**.
"""

# ================================================================ 01 repository analysis
main_pkgs = [('common', 4, 'ApiException, error handling, correlation id, clock, JSON helpers'), ('domain', 10, 'JPA entities'), ('dto', 1, 'API records'),
             ('integration', 5, 'identity lookup, lifecycle hooks, notifier: STUB implementations only'), ('repository', 10, 'Spring Data repositories'),
             ('scheduler', 1, 'outbox poller / timer trigger'), ('security', 5, 'Keycloak JWT resource server, role mapping, actor resolver'),
             ('service', 27, 'service interfaces + implementations (all business logic)'), ('storage', 2, 'local file object store'),
             ('web', 5, 'controllers: Case, Document, Report, Workflow, WebConfig'), ('workflow', 3, 'workflow definition model, validator, loader')]
w('01-repository-analysis-report.md', f"""
# 01 Repository analysis report - cancellation-service

{HEADER}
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
| E2E suite added | `e2e/` (separate Maven project): {len(src_text)} Java files, about {loc} lines, {len(cat)} test methods |

## 3. Package map
{table(['Package','Files','Role'], [(p, n, r) for p, n, r in main_pkgs])}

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
""")

# ================================================================ 02 architecture
w('02-architecture-and-dependency-report.md', f"""
# 02 Architecture and dependency report

{HEADER}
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
{table(['Dependency','Used for','Real or mocked in E2E','Notes'], [
 ('PostgreSQL 16','all state','Real (container)','Direct JDBC from the tests to verify state; needs `-Duser.timezone=UTC` in the test JVM'),
 ('Keycloak 26','login and JWT','Real (container)','E2E uses a dedicated public client `cancellation-e2e` created by `scripts/setup-e2e.sh`; the shipped realm is untouched'),
 ('nginx (ui)','proxy to /api','Real','All API tests go through it'),
 ('Superset','embedded dashboards','Real container present, **dashboards not configured**','Only authorisation/configuration paths of `/reports/guest-token` are tested'),
 ('National identity register','NIN/AIN lookup','**Stub** (service built-in)','Not testable as a real integration'),
 ('Lifecycle hooks (deactivate/reactivate ID, set stop-listed)','HOOK outbox rows','**Stub**','Delivery state is verified; effect on a real system is not'),
 ('Notifier (email/SMS)','NOTIFY outbox rows','**Stub**','Template existence only produces validator warnings'),
 ('Object storage','documents','Local file store','Bytes verified by round trip and SHA-256'),
 ('Kafka / any broker','-','Not present','No messaging tests are possible or needed; the outbox is the asynchronous mechanism')
])}

## 4. Data model (from V1)
Current state in `cs_case` (optimistic `version`), generic `cs_stage_record` (NOTICE, INTERVIEW, DISTRICT_REVIEW, ESCALATION, REVERSAL, REJECTION, CANCELLATION), append-only monthly-partitioned `cs_case_event` (trigger rejects UPDATE/DELETE), `cs_document`, `cs_outbox`, `cs_workflow_config`, `cs_ref_data`. Foreign keys exist only from `cs_case` to `cs_workflow_config`, and from `cs_stage_record` and `cs_document` to `cs_case`; **events and outbox have none** (tested as current behaviour, E2E-DB-05).

## 5. Concurrency and consistency mechanisms (all tested end to end)
Unique partial index for one open case per identifier (INT-12, INT-15, DB-02); idempotency-key unique index (INT-14, INT-16); pessimistic lock + `expectedVersion` (WF-19, WF-21, WF-22); `FOR UPDATE SKIP LOCKED` outbox and advisory-locked timers (ASY-01..07; a second service instance was **not** run).

## 6. Configuration surface relevant to testing
`CANCELLATION_TIMERS_CRON` (overlay sets every 10 s), `INTEGRATION_MODE=stub`, `REPORTS_ENABLED`, `REPORT_DASHBOARDS`, upload settings in reference data (`UPLOAD_MAX_MB`, `UPLOAD_MAX_FILES`, `UPLOAD_ALLOWED_TYPES`), `DOB_MANDATORY`, `DOB_MISMATCH_BLOCKS`, `APPLICATION_ID_PREFIX`. A setting's value is stored in the reference-data **label** (E2E-INT-19).

## 7. Observed architectural risks (details in 10)
No timeouts or retries on the Keycloak admin and Superset `RestClient`s; readiness probe does not include the database; no re-drive for DEAD outbox rows; no foreign keys on events/outbox; workflow publish has few safeguards.
""")

# ================================================================ 03 API inventory
ENDP = [
 ('GET','/api/v1/me','CaseController','Identity and roles of the caller','any authenticated','-',['E2E-Q-01','E2E-SEC-04','E2E-FLT-02']),
 ('POST','/api/v1/cases','CaseController','Submit a stop-listing (create case)','STOPLIST_SUBMITTER, LEGAL_OFFICER (per workflow `intake.roles`)','cs_case, cs_document, cs_case_event, cs_outbox, cs_stage_record',
   [f'E2E-INT-{i:02d}' for i in range(1,21)]+['E2E-SEC-05','E2E-SEC-09','E2E-SEC-11','E2E-SEC-12','E2E-SEC-13','E2E-DOC-11','E2E-WF-28','E2E-DB-02','E2E-DB-03','E2E-DB-09','E2E-PERF-02']),
 ('GET','/api/v1/cases?q=','CaseController','Search by application id or NIN/AIN (max 50)','any authenticated; results filtered by visibility','cs_case',['E2E-Q-02','E2E-Q-03','E2E-Q-05','E2E-SEC-04','E2E-SEC-11','E2E-SEC-16','E2E-PERF-01']),
 ('GET','/api/v1/cases/{applicationId}','CaseController','Case detail, stages, events, documents','assignee, reporter, owner or searchAll roles','cs_case, cs_stage_record, cs_case_event, cs_document',['E2E-Q-04','E2E-SEC-10','E2E-SEC-16','E2E-INT-01','E2E-PERF-01']),
 ('POST','/api/v1/cases/{applicationId}/actions','CaseController','Perform a workflow action','role + assignment per action definition','cs_case, cs_case_event, cs_stage_record, cs_document, cs_outbox',
   [f'E2E-WF-{i:02d}' for i in range(1,30) if i != 23]+['E2E-WF-23','E2E-WF-23b','E2E-DOC-10','E2E-SEC-05','E2E-SEC-09']),
 ('GET','/api/v1/queues','CaseController','Queues visible to the caller with counts','any authenticated; filtered by role','cs_case',['E2E-Q-06','E2E-Q-08','E2E-Q-09','E2E-PERF-01','E2E-FLT-01']),
 ('GET','/api/v1/queues/{code}/cases?page&size','CaseController','Paged cases of a queue (size clamped 1..100)','role listed on the queue','cs_case',['E2E-Q-03','E2E-Q-06','E2E-Q-07','E2E-Q-08']),
 ('POST','/api/v1/documents','DocumentController','Upload a staged document (multipart file + docType)','any authenticated','cs_document + local file',['E2E-DOC-01','E2E-DOC-03','E2E-DOC-04','E2E-DOC-05','E2E-DOC-06','E2E-SEC-14','E2E-SEC-18','E2E-INT-20']),
 ('GET','/api/v1/documents/{id}/content','DocumentController','Download a document','uploader (staged) or anyone who may view the case','cs_document, cs_case',['E2E-DOC-02','E2E-DOC-07','E2E-DOC-08','E2E-DOC-09','E2E-SEC-14']),
 ('GET','/api/v1/reports/guest-token?dashboard=','ReportController','Superset guest token','LEGAL_SUPERVISOR, EXECUTIVE_DIRECTOR, SYSTEM_ADMIN, AUDITOR','-',['E2E-REP-01','E2E-REP-02','E2E-REP-03']),
 ('GET','/api/v1/workflow','WorkflowController','Active workflow definition','any authenticated','cs_workflow_config',['E2E-Q-10','E2E-SEC-17','E2E-ADM-03']),
 ('GET','/api/v1/admin/workflow/versions','WorkflowController','List workflow versions','SYSTEM_ADMIN','cs_workflow_config',['E2E-ADM-01','E2E-ADM-02','E2E-SEC-09']),
 ('POST','/api/v1/admin/workflow/validate','WorkflowController','Validate a definition (no persistence)','SYSTEM_ADMIN','-',['E2E-ADM-01','E2E-ADM-03','E2E-ADM-04b']),
 ('POST','/api/v1/admin/workflow/drafts','WorkflowController','Save a draft version','SYSTEM_ADMIN','cs_workflow_config',['E2E-ADM-01','E2E-ADM-04']),
 ('POST','/api/v1/admin/workflow/{version}/publish','WorkflowController','Publish a draft','SYSTEM_ADMIN','cs_workflow_config',['E2E-ADM-01','E2E-ADM-05','E2E-ADM-06']),
 ('POST','/api/v1/admin/workflow/{version}/copy-to-draft','WorkflowController','Copy any version into a new draft','SYSTEM_ADMIN','cs_workflow_config',['E2E-ADM-05','E2E-ADM-06']),
 ('GET','/api/v1/ref-data/{type}','WorkflowController','Active reference items of a type','any authenticated (no role check)','cs_ref_data',['E2E-ADM-07','E2E-ADM-08','E2E-SEC-17','E2E-INT-19']),
 ('PUT','/api/v1/admin/ref-data/{type}/{code}','WorkflowController','Create/update/deactivate a reference item','SYSTEM_ADMIN','cs_ref_data',['E2E-ADM-01','E2E-ADM-07','E2E-INT-19']),
 ('GET','/actuator/health[/**], /actuator/info','Spring Actuator','Health and info (public)','public','-',['E2E-SEC-01','E2E-FLT-01']),
 ('GET','/actuator/prometheus and other /actuator/**','Spring Actuator','Metrics (only health, info, prometheus are exposed)','ROLE_CAN_ADMIN','-',['E2E-SEC-02','E2E-SEC-03']),
]
for e in ENDP:
    for t in e[6]: assert t in byid, (e[1], t)
EP_FULL = ENDP
w('03-api-inventory.md', f"""
# 03 API inventory

{HEADER}
18 controller endpoints (`CaseController` 7, `DocumentController` 2, `ReportController` 1, `WorkflowController` 8) plus the actuator routes. Base path `/api/v1`. Errors are RFC 7807 problem documents with an additional `code`. Business validation answers **422**, bean validation / malformed input **400** (`REQUEST_REJECTED`), unauthenticated **401** (Spring Security), wrong role **403**, hidden or unknown resource **404**, conflicts **409**.

{table(['#','Method','Path','Controller','Purpose','Authorisation','Persistence','Automated tests'], [(i+1,m,'`'+p+'`',c,pu,a,t,', '.join(x.replace('E2E-','') for x in ts)) for i,(m,p,c,pu,a,t,ts) in enumerate(ENDP)])}

Every endpoint has at least one automated test. Endpoint-level business error codes seen in the code and asserted by tests: `VALIDATION`, `ALREADY_OPEN`, `IDEMPOTENCY_KEY_USED`, `DOCUMENTS_REQUIRED`, `DOCUMENT_NOT_AVAILABLE`, `FILE_TYPE`, `FILE_TOO_LARGE`, `UNKNOWN_ACTION`, `UNKNOWN_USER`, `GUARD_FAILED`, `COMMENT_REQUIRED` (reported as `VALIDATION` when the comment field is required), `NOT_ALLOWED_IN_STATUS`, `CASE_CLOSED`, `STALE_VERSION`, `NO_OPEN_STAGE`, `EXTENSION_EXHAUSTED`, `INVALID_WORKFLOW`, `NOT_A_DRAFT`, `REPORTS_DISABLED`. **Not reachable by any E2E test**: `ID_NOT_FOUND` and `DOB_MISMATCH` (the identity stub accepted every identifier and date of birth used; I did not read or configure the stub to make it refuse), `NO_OPEN_STAGE` and `EXTENSION_EXHAUSTED` (no seeded action extends a timer or writes a stage that may be missing).
""")

# ================================================================ 04 workflow inventory
rows = []
for a in wf['actions']:
    rows.append((a['code'], 'SYSTEM' if a['system'] else ', '.join(a['roles'] or []), ', '.join(a['from'] or []), a['to'], ev_actions.get(a['code'], 0), ', '.join(act_refs(a['code'])) or '-'))
w('04-business-workflow-inventory.md', f"""
# 04 Business workflow inventory

{HEADER}
Source: the **active workflow definition read from the running service** (`GET /api/v1/workflow`), not from the design documents. Roles ({len(wf['roles'])}): {', '.join(wf['roles'])}. Statuses ({len(wf['statuses'])}), stages ({len(wf['stages'])}: {', '.join(wf['stages'])}), queues ({len(wf['queues'])}), actions ({len(actions)}).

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
"Executed events" = rows in `cs_case_event` left by E2E cases (cases are deleted by the cleanup, the append-only events stay). Cumulative over all development runs on {TODAY}; it proves the transition happened, not how often per run (evidence file: `docs/evidence/executed_transitions.txt`).

{table(['Action','Roles','From statuses','To','Executed events','E2E classes referencing it'], rows)}

- Actions executed successfully at least once: **{len(act_exec)} of {len(actions)}**.
- Not executed: **{', '.join(act_not) if act_not else 'none'}**. `REREG_APPROVED` and `REREG_REJECTED` are system actions without any API, timer or integration that triggers them (the validator itself warns: "Status RE_REGISTRATION_PENDING can only be left by system actions that no timer triggers"). `KEEP_PENDING_NOTICE` is covered by E2E-WF-29 added after the evidence snapshot was taken, so the snapshot does not show it; guard failure for it is shown by WF-10.
- Statuses never reached in the evidence snapshot: {', '.join(stat_not) if stat_not else 'none'} (`NOTICE_PENDING` is reached by E2E-WF-29).

## 3. Guards and rules found in the definition and asserted
`CANCEL_ALIEN` needs `idType == AIN` (WF-09); `CANCEL_RECORD`, `CLEAR_NOTICE`, `KEEP_PENDING_NOTICE` need NOTICE stage data `served` (WF-10); `ISSUE_NOTICE` / `CLEAR_FLAG` / `KEEP_PENDING_INTERVIEW` need INTERVIEW stage notes (WF-10); `ED_APPROVE_REREG` needs `reRegistrationRequired` (WF-11); mandatory documents per action: `SUBMIT_TO_LEGAL` (DISTRICT), `RECORD_INTERVIEW` (INTERVIEW), `REQUEST_REVERSAL` (REVERSAL) (WF-06, WF-13, DOC-10); comment required for `SUBMIT_TO_LEGAL`, `ED_REJECT`, `REQUEST_REVERSAL`, `ADMIN_REASSIGN`. NOTICE and REREGISTRATION document categories exist but no action requires them.

## 4. Business-logic points that may be wrong (highlighted, not encoded as truth)
1. Only `CLEARED` and `REVERSAL_APPROVED` close a case, so a `CANCELLED`, `AUTO_CANCELLED` or `REVERSAL_REJECTED` case stays "open" and blocks any new stop-listing of that NIN/AIN (E2E-WF-28 records the behaviour). If cancelled IDs should be re-listable after reversal rejection, the terminal set is wrong.
2. A supervisor cannot act on an officer's case (WF-15 observed 403) while all legal officers can search every case (Q-05) and read any attached document (DOC-08 observed 200). Confirm the intended segregation.
3. Idempotent replay returns the first outcome even when the new body differs (INT-14).
""")

# ================================================================ 05 scenarios
NOT_AUTOMATED = [
 ('UI-01','Angular UI browser flows (submit form, officer worklist, action dialogs, admin screens)','Not automated: no browser E2E written; UI repo not analysed','Playwright against `http://localhost:4200` with the same users'),
 ('SEC-X1','TLS, HSTS and secure cookies','Not applicable in the sandbox (plain HTTP behind compose)','Test on the real ingress'),
 ('SEC-X2','Rate limiting / brute-force throttling of the API','Not implemented in the service (no such feature found)','Gateway-level test if introduced'),
 ('INT-X1','Real national-identity register lookup, `ID_NOT_FOUND`, `DOB_MISMATCH`','Stub only; blocked','Contract tests when the real adapter exists'),
 ('INT-X2','Real notification delivery (email/SMS) and template content','Stub only; blocked','Add provider sandbox tests'),
 ('INT-X3','Real lifecycle hooks (deactivate/reactivate ID) in the ID system','Stub only; blocked','Contract tests'),
 ('MSG-X1','Outbox retry, backoff, DEAD state, manual re-drive','Not testable: stubs always succeed and there is no failure injection point; no re-drive API exists','Needs a failing stub or a fault-injectable adapter'),
 ('MSG-X2','Two service instances competing for outbox rows and timers (SKIP LOCKED, advisory lock)','Not run (single service container)','`docker compose up --scale service=2` plus assertions; not executed'),
 ('RPT-X1','Superset embedded dashboard content and real guest token','Dashboards not configured in the default stack','Configure `REPORT_DASHBOARDS`, then add a test'),
 ('REP-X2','Superset down / slow while a guest token is requested (no timeout configured)','Not executed','Fault test with `docker compose stop superset`'),
 ('DEP-X1','Windows `up.ps1` / `down.ps1` launchers','Not executable in the Linux sandbox','Run on a Windows machine'),
 ('DEP-X2','Cold start from an empty database and upgrade from an older schema','Cold start was done manually earlier in development; upgrade path not tested','Add a migration test with an older dump'),
 ('DEP-X3','Backup/restore, log shipping, monitoring alert rules','Out of scope','Operational test'),
 ('PERF-X1','Load and capacity (hundreds of concurrent users, soak)','Not done; only a small smoke test exists','Dedicated tool (k6/Gatling) in a production-like environment'),
 ('DATA-X1','Document virus scanning, retention and deletion','Not implemented / not found','-'),
]
groups = {}
for c in cat:
    for t in EXP[c['id']]['types'].split(','):
        groups.setdefault(t, []).append(c['id'])
sc = []
for t in 'ABCDEFGHIJKL':
    ids = groups.get(t, [])
    sc.append(f"### {t}. {TYPE[t]} ({len(ids)} automated test methods)\n" + ('\n'.join(f"- **{i}** {byid[i]['title']}" for i in sorted(ids)) if ids else '- none automated; see section 3'))
w('05-test-scenarios.md', f"""
# 05 Comprehensive test scenario document

{HEADER}
Scenarios are grouped by the categories A-L of the assessment brief. A test method can belong to several categories, so the per-category counts add up to more than {len(cat)}. IDs are the same strings that appear in the Java `@DisplayName`s and in 06 and 07.

## 1. Scenario counts
{table(['Category','Automated test methods'], [(f'{t}. {TYPE[t]}', len(groups.get(t, []))) for t in 'ABCDEFGHIJKL'])}

## 2. Scenarios by category
""" + '\n\n'.join(sc) + f"""

## 3. Scenarios identified but NOT automated
{table(['ID','Scenario','Status / reason','How to cover'], NOT_AUTOMATED)}

## 4. Categories with thin or no coverage (honest view)
- **G Integration**: no test method is tagged G because every real integration is a stub; the real dependencies that are exercised (PostgreSQL, Keycloak, nginx) appear throughout instead.
- **K Fault injection**: PostgreSQL stop/restart and Keycloak stop only (3 tests). Superset, disk-full, slow dependency and network partition scenarios were not run.
- **J Performance**: smoke level only (40 reads, 20 parallel submissions); this is not a load test.
""")

# ================================================================ 06 test cases
def case_fields(c):
    e = EXP[c['id']]; prof = profile_of(c)
    pre = 'Stack up (compose + E2E overlay); users from realm `nira`; token via client `cancellation-e2e`'
    if c['cls'] == 'AsyncE2E': pre += '; timer cron every 10 s'
    if c['cls'] == 'ResilienceE2E': pre += '; `E2E_COMPOSE_DIR` set; local sandbox only (stops containers)'
    if c['cls'] == 'AdminE2E': pre += '; side effect: publishing adds a workflow version'
    data = 'Generated per run: NIN `E2EN`+10 hex / AIN `E2EA`+10 hex, small valid PDF/PNG/JPG, mandatory documents read from reference data'
    steps = f"Executable specification: `{c['cls']}#{c['method']}` ({'parameterised, ' if c['param'] else ''}{execs(c)} execution(s)). Summary: {c['title']}"
    clean = 'Suite-wide listener deletes rows with id_value `E2E%`, file names `e2e-%` and ref type `E_TYPE_TEST`; events are append-only and remain'
    auto = {'default': 'Automated - default profile', 'defect': 'Automated - known-defect profile (expected to fail until fixed)', 'perf': 'Automated - perf profile', 'fault': 'Automated - fault profile'}[prof]
    return dict(id=c['id'], module=mod(c['id']), feature=c['title'].split(':')[0][:90], scenario=c['title'], ttype=', '.join(TYPE[t] for t in e['types'].split(',')), prio=e['prio'], pre=pre, data=data,
                steps=steps, api=e['api'], http=e['http'], db=e['db'], ev=e['ev'], clean=clean, auto=auto, result=result(c), execs=execs(c))
CF = [case_fields(c) for c in sorted(cat, key=lambda c: (c['id'].split('-')[1], c['id']))]
blocks = []
for f in CF:
    blocks.append(f"""### {f['id']} - {f['scenario']}
{table(['Field','Value'], [('Module',f['module']),('Feature',f['feature']),('Test type',f['ttype']),('Priority',f['prio']),('Preconditions',f['pre']),('Test data',f['data']),('Execution steps',f['steps']),
 ('API / component',f['api']),('Expected HTTP status / response',f['http']),('Expected DB state',f['db']),('Expected events / side effects',f['ev']),('Validation','Assertions in the test method'),('Cleanup',f['clean']),
 ('Automation status',f['auto']),('Last result',f"**{f['result']}** ({f['execs']} execution(s))")])}""")
w('06-detailed-test-cases.md', f"""
# 06 Detailed test cases

{HEADER}
{len(CF)} automated test methods ({sum(f['execs'] for f in CF)} executions with parameterisation) plus {len(NOT_AUTOMATED)} identified-but-not-automated scenarios (end of file). Priority scale: P0 = must never regress (data loss, security, core flow), P1 = important behaviour, P2 = edge or secondary, P3 = cosmetic or low risk. "Execution steps" point to the Java method, which is the authoritative, executable step list; steps are not duplicated in prose to avoid drift.

The same data is in `NIRA_Cancellation_E2E_Test_Catalog.xlsx` (sheet *Test cases*).

""" + '\n\n'.join(blocks) + "\n\n## Not automated\n" + table(['ID','Scenario','Reason','How to cover'], NOT_AUTOMATED))

# ================================================================ 07 traceability
FEATURES = [
 ('FT-01','Case intake and validation',[f'E2E-INT-{i:02d}' for i in (1,2,3,5,6,7,8,9,10,11,17,18)]),
 ('FT-02','Duplicate prevention (one open case per NIN/AIN)',['E2E-INT-11','E2E-INT-12','E2E-INT-15','E2E-DB-02','E2E-WF-28']),
 ('FT-03','Idempotent submission',['E2E-INT-14','E2E-INT-16','E2E-DB-03']),
 ('FT-04','Mandatory documents and document handling',['E2E-INT-13','E2E-DOC-01','E2E-DOC-02','E2E-DOC-03','E2E-DOC-04','E2E-DOC-05','E2E-DOC-06','E2E-DOC-09','E2E-DOC-10','E2E-DOC-12','E2E-INT-20']),
 ('FT-05','Document access control',['E2E-DOC-07','E2E-DOC-08','E2E-DOC-11','E2E-SEC-14']),
 ('FT-06','Assignment (round robin, reassign)',['E2E-INT-03','E2E-INT-04','E2E-WF-25','E2E-PERF-02']),
 ('FT-07','Workflow actions, guards and statuses',[f'E2E-WF-{i:02d}' for i in range(1,23) if i not in (14,15,16)]+['E2E-WF-23','E2E-WF-23b','E2E-WF-24','E2E-WF-29']),
 ('FT-08','Authorisation of actions',['E2E-WF-14','E2E-WF-15','E2E-WF-16','E2E-WF-13','E2E-SEC-09']),
 ('FT-09','Optimistic locking and concurrency',['E2E-WF-19','E2E-WF-21','E2E-WF-22','E2E-INT-15','E2E-INT-16']),
 ('FT-10','Audit trail (append-only events)',['E2E-WF-20','E2E-WF-26','E2E-WF-27','E2E-DB-07']),
 ('FT-11','Timers (auto-expiry)',['E2E-ASY-01','E2E-ASY-02','E2E-ASY-03','E2E-ASY-04']),
 ('FT-12','Outbox / notifications / hooks',['E2E-ASY-05','E2E-ASY-06','E2E-ASY-07','E2E-FLT-03','E2E-PERF-03','E2E-WF-01','E2E-WF-08','E2E-WF-11']),
 ('FT-13','Search, queues, visibility',[f'E2E-Q-{i:02d}' for i in range(1,11)]),
 ('FT-14','PII masking and log hygiene',['E2E-SEC-16','E2E-Q-03','E2E-DB-09']),
 ('FT-15','Authentication and transport hardening',['E2E-SEC-01','E2E-SEC-02','E2E-SEC-03','E2E-SEC-04','E2E-SEC-05','E2E-SEC-06','E2E-SEC-07','E2E-SEC-08','E2E-SEC-15','E2E-SEC-17','E2E-SEC-18']),
 ('FT-16','Injection and mass-assignment resistance',['E2E-SEC-11','E2E-SEC-12','E2E-SEC-13']),
 ('FT-17','Workflow administration and versioning',['E2E-ADM-01','E2E-ADM-02','E2E-ADM-03','E2E-ADM-04','E2E-ADM-04b','E2E-ADM-05','E2E-ADM-06']),
 ('FT-18','Reference data and settings',['E2E-ADM-07','E2E-ADM-08','E2E-INT-19']),
 ('FT-19','Reports (guest token)',['E2E-REP-01','E2E-REP-02','E2E-REP-03']),
 ('FT-20','Database schema integrity',['E2E-DB-01','E2E-DB-04','E2E-DB-05','E2E-DB-06','E2E-DB-08']),
 ('FT-21','Resilience',['E2E-FLT-01','E2E-FLT-02','E2E-FLT-03']),
 ('FT-22','Performance smoke',['E2E-PERF-01','E2E-PERF-02','E2E-PERF-03']),
 ('FT-23','BRD gap fixes: district return to the referrer, waiting cases picked up, creator name',['E2E-GAP-01','E2E-GAP-02','E2E-GAP-03','E2E-GAP-04','E2E-GAP-05']),
]
for f in FEATURES:
    for t in f[2]: assert t in byid, (f[0], t)
covered_ids = {t for f in FEATURES for t in f[2]} | {t for e in ENDP for t in e[6]}
orphans = sorted(set(byid) - covered_ids)
fx = lambda ids: ', '.join(i.replace('E2E-', '') for i in sorted(set(ids)))
w('07-traceability-matrix.md', f"""
# 07 Traceability matrix

{HEADER}
No numbered business-requirement document (BRD clause list) was available to this assessment, so **features are derived from the implemented behaviour and the design documents** and are labelled FT-xx. Where a requirement tag such as CL-xx / CF-xx appears in the seed data it is only noted, a clause-level BRD trace was not possible.

## 1. Feature to tests
{table(['Feature','Description','Tests','Executions','Result'], [(fid, d, fx(ids), sum(execs(byid[i]) for i in set(ids)), 'all PASS' if all(result(byid[i])=='PASS' for i in ids) else 'incl. known-defect failure: '+', '.join(i.replace('E2E-','') for i in ids if result(byid[i])!='PASS')) for fid,d,ids in FEATURES])}

## 2. API endpoint to tests
{table(['Endpoint','Tests','Result'], [(m+' `'+p+'`', fx(ts), 'all PASS' if all(result(byid[i])=='PASS' for i in ts) else 'incl. known-defect failure: '+', '.join(i.replace('E2E-','') for i in ts if result(byid[i])!='PASS')) for m,p,c,pu,a,t,ts in ENDP])}

## 3. Workflow action to tests (see 04 for evidence)
{table(['Action','E2E classes referencing it','Executed events in evidence snapshot'], [(a, ', '.join(act_refs(a)) or '**none**', ev_actions.get(a, 0)) for a in actions])}

## 4. Gap analysis
- Actions with **no** successful execution in the evidence snapshot: {', '.join(act_not)} (see 04: two are untriggerable system actions; `KEEP_PENDING_NOTICE` is covered by E2E-WF-29, added after the snapshot).
- Tests that map to no feature and no endpoint: {', '.join(i.replace('E2E-','') for i in orphans) if orphans else 'none'}.
- Endpoints without a test: none. Error codes without a test: `ID_NOT_FOUND`, `DOB_MISMATCH`, `NO_OPEN_STAGE`, `EXTENSION_EXHAUSTED`.
- Not covered at all: browser UI, TLS, real integrations, outbox failure/DEAD path, multi-instance behaviour, load (see 05 section 3 and 11).
""")

# ================================================================ 09 execution report
import xml.etree.ElementTree as ET
RES = os.environ.get('E2E_RESULTS', '/tmp/e2e-results')
cls_rows = []
for prof in ('default', 'defect', 'perf', 'fault'):
    for f in sorted(glob.glob(os.path.join(RES, prof, 'TEST-*.xml'))):
        r = ET.parse(f).getroot()
        n = int(r.get('tests'))
        if n == 0: continue
        cls_rows.append((prof, r.get('name').split('.')[-1], n, n - int(r.get('failures')) - int(r.get('errors')) - int(r.get('skipped')), int(r.get('failures')) + int(r.get('errors')), int(r.get('skipped')), r.get('time')))
ex = []
for f in sorted(glob.glob(os.path.join(RES, 'existing', 'TEST-*.xml'))):
    r = ET.parse(f).getroot(); ex.append((r.get('name').split('.')[-1], r.get('tests'), r.get('failures'), r.get('errors'), r.get('skipped')))
obs = []
for fn in ('default', 'fault'):
    p = os.path.join(RES, fn, 'observations.txt')
    if os.path.exists(p): obs += [l.strip() for l in open(p) if l.strip()]
perf = open(os.path.join(RES, 'perf', 'numbers.txt')).read().strip().splitlines() if os.path.exists(os.path.join(RES, 'perf', 'numbers.txt')) else []
failed = [c for c in cat if result(c).startswith('FAIL')]
unexpected = [c for c in failed if 'defect' not in c['tags']]
ASSESS = [
 ('Modules analysed', '11 main packages, 4 controllers, database scripts (ddl/dml), workflow seed, compose stack'),
 ('APIs identified', '18 controller endpoints + 2 actuator route groups (20 rows in 03)'),
 ('Business workflows identified', '11 (W1-W11 in 04); 25 workflow actions, 16 statuses, 7 stages, 11 queues, 7 roles'),
 ('Scenarios identified', f'{len(cat)} automated + {len(NOT_AUTOMATED)} not automated = {len(cat)+len(NOT_AUTOMATED)}'),
 ('Test cases documented', f'{len(cat)} automated test methods (06) + {len(NOT_AUTOMATED)} manual/not-automated entries'),
 ('Test cases automated', f'{len(cat)} methods = {tot["executions"]} executions with parameterisation'),
 ('Test cases executed', f'{tot["executions"]} executions of {len(cat)} methods (all methods executed at least once)'),
 ('Passed', f'{tot["passed"]}'),
 ('Failed', f'{tot["failed"]} - all {len(failed)} are the known-defect tests that assert the correct behaviour ({", ".join(c["id"].replace("E2E-","") for c in failed)}); unexpected failures: {len(unexpected)}'),
 ('Blocked / skipped', f'{tot["skipped"]} skipped executions; {len(NOT_AUTOMATED)} scenarios could not be automated or run (stubs, no UI test, no TLS, ...)'),
 ('Missing functionality / testability gaps', 'see 11 (G-01..G-14)'),
 ('Critical risks', 'none rated critical; 3 confirmed defects (medium) and 13 risks/observations in 10'),
 ('Remaining manual testing', 'UI in a browser, real integrations, TLS/ingress, multi-instance, load, Windows launchers, upgrade/migration, backup/restore'),
]
w('09-test-execution-report.md', f"""
# 09 Test execution report

{HEADER}
## 1. Final quantitative assessment
{table(['Item','Value'], ASSESS)}

Counts are computed from the surefire XML of the runs below, not typed by hand. A passing run means the assertions in the test passed against the sandbox; it is not a statement that the product is production ready.

## 2. Environment
Linux sandbox, Docker {'29.x'}, OpenJDK 21, Maven 3.9.11; compose services postgres 16, keycloak 26.0, service (built locally from `cancellation-service` HEAD `8291ecf`), ui (nginx), superset. Service published on 127.0.0.1:18080, Postgres on 127.0.0.1:5433 through `e2e/docker-compose.e2e.yml`; timers every 10 s. Database was not empty before the first run (3 pre-existing cases, still present after the final run: the cleanup only removes `E2E%` data).

## 3. Runs (profiles)
{table(['Profile','Command','Methods','Executions','Passed','Failed','Skipped'], [
 ('default','`mvn test`',prof_tot['default']['methods'],prof_tot['default']['executions'],prof_tot['default']['passed'],prof_tot['default']['failed'],prof_tot['default']['skipped']),
 ('defect','`mvn test -De2e.groups=defect -De2e.excludedGroups=none`',prof_tot['defect']['methods'],prof_tot['defect']['executions'],prof_tot['defect']['passed'],prof_tot['defect']['failed'],prof_tot['defect']['skipped']),
 ('perf','`... -De2e.groups=perf ...`',prof_tot['perf']['methods'],prof_tot['perf']['executions'],prof_tot['perf']['passed'],prof_tot['perf']['failed'],prof_tot['perf']['skipped']),
 ('fault','`... -De2e.groups=fault ...` (stops and restarts postgres/keycloak containers)',prof_tot['fault']['methods'],prof_tot['fault']['executions'],prof_tot['fault']['passed'],prof_tot['fault']['failed'],prof_tot['fault']['skipped']),
 ('**total**','',len(cat),tot['executions'],tot['passed'],tot['failed'],tot['skipped'])])}

The default run took about 2 minutes (the async class alone about 70 s because it waits for the 10 s timer cycle). Runs were made repeatedly while developing; the numbers above are from the **final** run of each profile, made after the last change to the test code.

## 4. Per class (final run of each profile)
{table(['Profile','Class','Executions','Passed','Failed','Skipped','Seconds'], cls_rows)}

## 5. Per module
{table(['Module','Methods','Executions','Passed','Failed'], [(m, v['methods'], v['executions'], v['passed'], v['failed']) for m, v in sorted(by_mod.items())])}
Priority mix of the {len(cat)} methods: {', '.join(f'{k}: {v}' for k, v in sorted(by_prio.items()))}.

## 6. Failures
{table(['Test','What it asserts','Observed','Defect'], [(c['id'], c['title'], 'assertion failed (current behaviour is wrong)', {'E2E-INT-20':'D-01','E2E-DOC-11':'D-02','E2E-DB-09':'D-03'}.get(c['id'],'?')) for c in failed])}
These three tests encode the **correct** behaviour and fail because of confirmed service defects. They are tagged `defect` and excluded from the default run so the default run stays a regression signal; they should be moved back into the default profile when the defects are fixed.

## 7. Observations printed by tests (recorded, not judged)
{chr(10).join('- `'+o[:230]+'`' for o in sorted(set(obs)))}
{chr(10).join('- `'+p+'`' for p in perf)}
Performance numbers come from one run on a laptop-class sandbox with one service instance and prove nothing about capacity.

## 8. Existing tests (run for baseline, unchanged)
{table(['Class','Tests','Failures','Errors','Skipped'], ex)}
Run with `CS_TEST_DB_URL/USER/PASSWORD` pointing at the sandbox Postgres and `JAVA_TOOL_OPTIONS=-Duser.timezone=UTC`. Each run creates its own schema (`it_...`, `sec_...`); two leftover schemas from this run were dropped by hand.

## 9. Problems met while building the suite (all in the test code or setup, none changed production code)
JDBC time-zone rejected by postgres:16 (`Asia/Calcutta`) -> test JVM pinned to UTC; `cs_case_event` is append-only so cleanup cannot delete events; reference-data type names cannot contain digits (`E2E_TYPE` was refused, `E_TYPE_TEST` used); surefire's default include pattern ignores `*E2E` class names (explicit include added); Keycloak occasionally answered 401 to a burst of password logins (token fetch is now serialised with 3 attempts); a test I wrote assumed `queues=[]` is rejected by the validator (it is not, see R-03) and had created a stray DRAFT workflow version, which was deleted by hand from the sandbox DB.

## 10. Not executed
See 05 section 3 and 11. In particular: no browser/UI test, no TLS, no real integration, no outbox failure path, no multi-instance run, no load test.
""")

# ================================================================ 10 defects and risks
DEFECTS = [
 ('D-01','Medium','`UPLOAD_MAX_FILES` (10) is never enforced; a case was created with 12 files','E2E-INT-20','Unbounded number of attachments per case/action; storage and review burden','Enforce the setting in case creation and action documents (not changed: instructions forbid editing production code to make tests pass)'),
 ('D-02','Medium','A staged document uploaded by user A can be attached to a case by user B (uploader is not checked on attach)','E2E-DOC-11','Needs the document UUID (random), so exploitation is hard, but it breaks the ownership rule that download enforces','Check `uploaded_by == actor` when attaching'),
 ('D-03','Medium','The full NIN/AIN is written to the service log: Hibernate\'s JDBC error logger prints the unique-key detail `Key (id_type, id_value)=(NIN, ...)` on a duplicate submission, even after the service\'s own log line was fixed in `8291ecf`','E2E-DB-09','Personal identifier in logs','Not verified: lowering/disabling `org.hibernate.orm.jdbc.error` logging or catching the violation before it is logged'),
]
RISKS = [
 ('R-01','High (business)','CANCELLED, AUTO_CANCELLED and REVERSAL_REJECTED are not terminal, so those cases stay open and block any new stop-listing of the same NIN/AIN','E2E-WF-28','Confirm with the client whether this is intended'),
 ('R-02','High (ops)','Readiness probe stays UP while the database is down (`/actuator/health/readiness` = 200); overall `/actuator/health` answered 503 once and did not answer within 5 s in the last run','E2E-FLT-01','An orchestrator would keep routing traffic to an instance that cannot serve; include the DB in the readiness group'),
 ('R-03','Medium','The workflow validator accepts a definition with no queues; publishing it would leave nobody able to work cases. Few safeguards exist for publishing (a mistake in config can break all cases)','E2E-ADM-04b','Add validator rules (queues for every non-terminal status, reachability) and a dry-run against existing cases'),
 ('R-04','Medium','Outbox rows that exhaust 8 attempts become DEAD and nothing can re-drive them; this path could not be tested because the stubs never fail','-','Add a re-drive API/job and a failing adapter for tests'),
 ('R-05','Medium','No timeouts or retries on the Keycloak admin and Superset `RestClient`s; a slow dependency can hold request threads','-','Not executed (Superset is not configured); add timeouts and a fault test'),
 ('R-06','Low','All legal officers can search every case and read any attached document; a supervisor cannot act on a colleague\'s case (403)','E2E-Q-05, E2E-DOC-08, E2E-WF-15','Confirm least-privilege intent'),
 ('R-07','Low','`GET /ref-data/{type}` has no role check (any authenticated user can read all reference data, including SETTING values such as T&C text)','E2E-ADM-07, E2E-SEC-17','Restrict SETTING if values become sensitive'),
 ('R-08','Low','No foreign key from `cs_case_event` or `cs_outbox` to `cs_case`; events outlive deleted cases','E2E-DB-05','Document as intended (append-only audit) or add a FK that cannot cascade'),
 ('R-09','Low','Idempotent replay ignores a different request body and returns the first result','E2E-INT-14','Consider rejecting a changed payload for the same key'),
 ('R-10','Low','A request to `/cases/garbage%20id` (percent sign re-encoded by the HTTP client) answered 401 for an authenticated user; with a correctly encoded path the service returns 404. Root cause not investigated','E2E-Q-04','Check which component (proxy or Spring Security firewall) answers 401'),
 ('R-11','Low','A previously issued token keeps working while Keycloak is down (and until it expires, 900 s); there is no revocation check','E2E-FLT-02','Normal for stateless JWT, but document it'),
 ('R-12','Info','A setting\'s value is stored in the reference-data `label`; an administrator who edits `meta.value` changes nothing','E2E-INT-19','Document or add validation'),
 ('R-13','Info','After publishing a workflow the old definition may still be used for up to about 5 s (cache)','E2E-ADM-06','Document'),
]
assert len(RISKS) == 13
w('10-defect-and-risk-report.md', f"""
# 10 Defect and risk report

{HEADER}
Severity is my judgement. **Confirmed defects** have a failing automated test that asserts the correct behaviour. **Risks and observations** are behaviours that a test recorded or that were inferred; they may be intended and need a business or architecture decision. No production code was modified to make tests pass.

## 1. Confirmed defects
{table(['ID','Severity','Description','Test','Impact','Suggested direction'], DEFECTS)}

## 2. Risks and observations
{table(['ID','Rating','Description','Evidence','Suggested direction'], RISKS)}

## 3. Fixed earlier in this engagement (before the suite existed)
`db6d1bf` type-mismatch parameters answer 400; `44583d2` missing notification template is a validator warning; `fedebbc` length validation of contact/free-text fields answers 422 instead of a database error; `8291ecf` the service no longer logs the database DETAIL line (D-03 shows another logger still does). E2E-INT-08 now guards the length validation.

## 4. Things I could not judge
Whether the business rules above are right; whether Superset, the real identity register or the notifier behave differently from the stubs; behaviour with more than one service instance; real-world volumes.
""")

# ================================================================ 11 gaps
GAPS = [
 ('G-01','Testability','No failure-injection point in the stub integrations (identity, lifecycle, notifier), so outbox retry/DEAD and `ID_NOT_FOUND`/`DOB_MISMATCH` cannot be tested end to end','Make the stub mode configurable (fail N times / unknown ids)'),
 ('G-02','Testability','Timers can only be triggered by editing `due_at` in the database and waiting for the cron; the service clock is not controllable from outside','Test-only endpoint or profile with a settable clock (must never exist in production)'),
 ('G-03','Testability','No API to delete test data; `cs_case_event` is append-only, so cleanup leaves orphan events and the suite must use direct SQL','Dedicated schema/database per run, or a test tenant marker'),
 ('G-04','Testability','The UI proxy forwards only `/api/`; actuator tests need the service port published (overlay does this)','Keep the overlay out of production compose'),
 ('G-05','Testability','The shipped Keycloak realm has no public client with direct grants; the suite adds `cancellation-e2e` with `scripts/setup-e2e.sh`','Provide a test realm export'),
 ('G-06','Testability','No OpenAPI/Swagger document in the repository (a Postman/OpenAPI file was offered earlier, not produced)','Generate the contract and use it for schema assertions'),
 ('G-07','Missing functionality','No API to list, inspect or re-drive DEAD outbox rows','See R-04'),
 ('G-08','Missing functionality','Nothing triggers `REREG_APPROVED` / `REREG_REJECTED`; cases can stay in `RE_REGISTRATION_PENDING` forever','Define the integration or an admin action'),
 ('G-09','Missing functionality','No API to delete or replace an uploaded document (state DELETED is only filtered on read)','Confirm requirement'),
 ('G-10','Missing functionality','No pagination on search (hard limit 50)','Confirm requirement'),
 ('G-11','Missing functionality','Cancelled / auto-cancelled / reversal-rejected cases are never closed','See R-01'),
 ('G-12','Coverage','No browser UI E2E; Angular UI untested','Playwright'),
 ('G-13','Coverage','Single service instance only; SKIP LOCKED and advisory-lock behaviour with two instances not exercised','`--scale service=2` run'),
 ('G-14','Coverage','Superset dashboards, TLS, load, upgrade/migration and Windows launchers not covered','See 05 section 3'),
]
w('11-missing-functionality-and-testability-gaps.md', f"""
# 11 Missing functionality and testability gaps

{HEADER}
{table(['ID','Kind','Gap','Suggestion'], GAPS)}
""")

# ================================================================ 00 index
w('00-index.md', f"""
# E2E test documentation - index

{HEADER}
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

Headline (full table in 09): {len(cat)} automated test methods, {tot['executions']} executions, {tot['passed']} passed, {tot['failed']} failed (the 3 known-defect tests), {tot['skipped']} skipped; {len(NOT_AUTOMATED)} scenarios not automated.
`catalog.json` is the machine-readable catalogue the documents are generated from; `evidence/` holds the raw material (surefire XML of each profile, workflow definition read from the running service, executed-transition counts).
""")
