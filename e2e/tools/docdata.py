"""Hand-written expectations per automated test. Each line: id | types | priority | API/component | expected HTTP | expected DB state | expected events / side effects.
Types follow the brief: A functional, B positive, C negative, D boundary, E API, F DB, G integration, H messaging/event-driven, I security,
J performance/reliability, K fault injection, L configuration/deployment.  These describe what the automated test ASSERTS."""
EXPECT = """
E2E-INT-01|A,B,E,F,H|P0|POST /cases|201 + applicationId CSP-yyyy-nnnnnnnnn, status UNDER_REVIEW|cs_case row (reporter, assignee, version 1, closed_at null); 2 documents ATTACHED with SHA-256|events SUBMIT, REVIEW; outbox rows reach SENT (set stop-listed, status message, STOP_LIST_SUBMITTED)
E2E-INT-02|A,B|P1|POST /cases (AIN)|201|id_type = AIN|events SUBMIT, REVIEW
E2E-INT-03|A,B|P2|POST /cases as legal officer|201|assignee is the other legal officer|-
E2E-INT-04|A|P1|POST /cases x4|201 each|assignees alternate between the two officers|-
E2E-INT-05|C|P1|POST /cases|422 VALIDATION naming the field|no case row|-
E2E-INT-06|C|P1|POST /cases|422|no case row|-
E2E-INT-07|C|P1|POST /cases|422 (reasonComment / requestingEntityOther named for OTHER)|no case row|-
E2E-INT-08|D|P1|POST /cases|201 at the limit, 422 one above|rows at the limit stored|-
E2E-INT-09|C,E|P1|POST /cases|400 / 422 / 415 REQUEST_REJECTED|no case row|-
E2E-INT-10|B|P2|POST /cases, GET /cases/{id}|201|text stored and returned verbatim|-
E2E-INT-11|A,D|P1|POST /cases|201 then 409 ALREADY_OPEN|id_type/id_value stored trimmed + upper-case|-
E2E-INT-12|C,F|P0|POST /cases|409 ALREADY_OPEN|one case row; second document set still STAGED and unattached|no extra events
E2E-INT-13|C,F|P0|POST /cases|422 DOCUMENTS_REQUIRED / DOCUMENT_NOT_AVAILABLE|no case row; fresh documents remain STAGED|-
E2E-INT-14|A,E|P0|POST /cases + Idempotency-Key|201; replay 201 same applicationId; other user 409 IDEMPOTENCY_KEY_USED; malformed key 422|one row per key|-
E2E-INT-15|J,C|P0|POST /cases x8 in parallel|exactly one 201, rest 409|one case row; two documents attached|-
E2E-INT-16|J|P0|POST /cases x6 in parallel, same key|no 5xx, at least one 201|one row per key|-
E2E-INT-17|D,C|P2|POST /cases|201 valid / leap day; 400 invalid or impossible|date_of_birth stored|-
E2E-INT-18|A,F|P2|POST /cases x5|201|application-id sequence strictly increasing|-
E2E-INT-19|L,A|P1|PUT /admin/ref-data/SETTING/DOB_MANDATORY + POST /cases|422 naming dateOfBirth while on; 201 after restoring|setting restored in finally block|-
E2E-INT-20|C,D|P1|POST /cases with 12 files|422 expected (KNOWN DEFECT: service answers 201, limit not enforced)|-|-
E2E-SEC-01|I,L|P1|GET /actuator/health|200 without component details|-|-
E2E-SEC-02|I|P0|GET /actuator/prometheus|401 anonymous, 403 submitter, 200 admin|-|-
E2E-SEC-03|I|P0|GET /actuator/{env,beans,heapdump,...}|not available to anyone (403/404)|-|-
E2E-SEC-04|I|P0|10 GET endpoints|401 without token|-|-
E2E-SEC-05|I|P0|7 write endpoints|401 without token|no change|-
E2E-SEC-06|I|P0|any /api endpoint|401 for malformed, tampered, alg=none and expired tokens|-|-
E2E-SEC-07|I|P1|/api/**|nosniff, DENY, no-referrer, X-Correlation-Id present; no Server header|-|-
E2E-SEC-08|I|P1|CORS preflight|configured origin allowed, others not|-|-
E2E-SEC-09|I|P0|admin APIs, POST /cases, actions|403 for wrong roles|no change|-
E2E-SEC-10|I|P0|GET /cases/{id}|404 (existence not revealed)|-|-
E2E-SEC-11|I|P0|GET /cases, POST /cases|payload treated as data, no 5xx|cs_case still intact|-
E2E-SEC-12|I|P1|POST /cases, GET /cases/{id}|script text stored and returned inertly, JSON content type + nosniff|-|-
E2E-SEC-13|I|P1|POST /cases|201, server-controlled fields in body ignored|status, assignee, reporter set by server|-
E2E-SEC-14|I|P0|POST /documents, GET /documents/{id}/content|sanitised names; traversal ids rejected|file name has no separators|-
E2E-SEC-15|I|P1|error responses|no stack trace or class names|-|-
E2E-SEC-16|I|P0|GET /cases, GET /cases/{id}|identifier masked in lists, full only in permitted detail|-|-
E2E-SEC-17|I|P1|GET /workflow, GET /ref-data/{type}|no secrets in payload|-|-
E2E-SEC-18|I,J|P2|POST /documents (13 MB)|4xx, never 5xx|no document row|-
E2E-DOC-01|B,F|P0|POST /documents|200 with size|STAGED row: size, type, uploader, SHA-256 matches|-
E2E-DOC-02|B,E|P0|POST /documents, GET /documents/{id}/content|200, bytes identical, Content-Disposition, nosniff|-|-
E2E-DOC-03|C|P0|POST /documents|422 (FILE_TYPE for spoofed content)|no document row|-
E2E-DOC-04|D|P1|POST /documents|200 at exactly 10 MB; 422 FILE_TOO_LARGE at +1 byte|row for the 10 MB file|-
E2E-DOC-05|C|P1|POST /documents|422 unknown category; 400 missing part|-|-
E2E-DOC-06|I,C|P1|POST /documents|200|stored file_name and object_key contain no separators / ..|-
E2E-DOC-07|I|P0|GET /documents/{id}/content|200 uploader; 404 others; 401 anonymous|-|-
E2E-DOC-08|I,A|P1|GET /documents/{id}/content|200 reporter, assignee, oversight roles; other legal officer 200 (observation); district officer 200/404|-|-
E2E-DOC-09|C|P2|GET /documents/{id}/content|404 unknown, 400 malformed|-|-
E2E-DOC-10|C|P1|POST /cases/{id}/actions|422 DOCUMENTS_REQUIRED|wrong-category document stays STAGED|-
E2E-DOC-11|I,C|P0|POST /cases|4xx expected (KNOWN DEFECT: another user's staged document can be attached)|-|-
E2E-WF-01|A,B,H|P0|POST /cases/{id}/actions|200 per step|status CANCELLED; NOTICE stage recorded|events SUBMIT, REVIEW, ISSUE_NOTICE, RECORD_NOTICE_SERVICE, CANCEL_RECORD; outbox DEACTIVATE_ID + CANCELLATION_APPROVED
E2E-WF-02|A,B|P0|POST /cases/{id}/actions|200|CLEARED, closed_at set, stages closed|-
E2E-WF-03|A,B|P0|POST /cases/{id}/actions|200|CLEARED, closed_at set; interview document attached|-
E2E-WF-04|A,B|P1|POST /cases/{id}/actions|200|INTERVIEW_PENDING then NOTICE_ISSUED|-
E2E-WF-05|A,B|P0|POST /cases/{id}/actions|200|DISTRICT_REVIEW (assigned to district officer) -> DISTRICT_REVIEW_COMPLETED (back to legal) -> NOTICE_ISSUED|-
E2E-WF-06|C|P1|POST /cases/{id}/actions|422 COMMENT_REQUIRED/VALIDATION and DOCUMENTS_REQUIRED|status unchanged|-
E2E-WF-07|A,B|P1|POST /cases/{id}/actions|200|ESCALATION stage then CANCELLED|-
E2E-WF-08|A,B,H|P0|POST /cases/{id}/actions|200|CLEARED, closed_at set|outbox CANCELLATION_REJECTED
E2E-WF-09|C,A|P1|POST /cases/{id}/actions|422 GUARD_FAILED for NIN; 200 for AIN|NIN case unchanged|-
E2E-WF-10|C|P1|POST /cases/{id}/actions|422 GUARD_FAILED|status unchanged|-
E2E-WF-11|A,B,H|P0|POST /cases/{id}/actions|200; ED_APPROVE reactivates, ED_APPROVE_REREG needs reRegistrationRequired=true (422 GUARD_FAILED otherwise)|REVERSAL_APPROVED closed / RE_REGISTRATION_PENDING open|outbox REACTIVATE_ID
E2E-WF-12|C,B|P1|POST /cases/{id}/actions|422 without comment; 200 with comment|REVERSAL_REJECTED|-
E2E-WF-13|C,I|P1|POST /cases/{id}/actions|422 DOCUMENTS_REQUIRED; 403 for submitter|status unchanged|-
E2E-WF-14|I,C|P0|POST /cases/{id}/actions|403 or 404 for non-owner roles|status unchanged; no new events|-
E2E-WF-15|I,C|P1|POST /cases/{id}/actions|403 for admin; supervisor result recorded as observation (403)|-|-
E2E-WF-16|I,C|P0|POST /cases/{id}/actions|403 for system actions; 422 UNKNOWN_ACTION; 400/422 for missing action|no new events|-
E2E-WF-17|C|P1|POST /cases/{id}/actions|403/409 NOT_ALLOWED_IN_STATUS|status unchanged|-
E2E-WF-18|C|P0|POST /cases/{id}/actions|409 CASE_CLOSED|no new events|-
E2E-WF-19|C,J|P0|POST /cases/{id}/actions|409 STALE_VERSION; without expectedVersion 200|case untouched on conflict|-
E2E-WF-20|A,F|P1|POST /cases/{id}/actions|200|version +1 per action; events contiguous (from_status = previous to_status)|-
E2E-WF-21|J,C|P0|POST /cases/{id}/actions x2 in parallel|one 200, one 409|3 events total; version +1|-
E2E-WF-22|J,C|P0|POST /cases/{id}/actions x10 in parallel|no 5xx; exactly one 200|exactly one ESCALATE event|-
E2E-WF-23|C|P1|POST /cases/{id}/actions|422 VALIDATION naming the missing required field|status unchanged|-
E2E-WF-23b|A,D|P2|POST /cases/{id}/actions|200 when optional fields omitted|-|-
E2E-WF-24|C|P1|POST /cases/{id}/actions|422 for unknown reference code, malformed date, unknown unit|status unchanged; no new events|-
E2E-WF-25|A,C|P1|POST /cases/{id}/actions (ADMIN_REASSIGN)|422 without comment; 422 UNKNOWN_USER; 200 success; old owner 403|assignee changed, status unchanged|-
E2E-WF-26|F,I|P0|database|UPDATE and DELETE on cs_case_event rejected|events unchanged|-
E2E-WF-27|A,F|P1|POST /cases/{id}/actions|200|event stores comment, actor and the caller's X-Correlation-Id|-
E2E-WF-28|A|P1|POST /cases (second stop-listing)|409 ALREADY_OPEN after CANCELLED (CURRENT BEHAVIOUR, needs business confirmation)|closed_at stays null for CANCELLED|-
E2E-WF-29|A,B|P1|POST /cases/{id}/actions|200|NOTICE_PENDING reachable; RECORD_NOTICE_SERVICE keeps status; CANCEL_RECORD / CLEAR_NOTICE allowed|-
E2E-Q-01|E,I|P1|GET /me|200 with the caller's roles only|-|-
E2E-Q-02|A,E|P0|GET /cases?q=|200 finds by application id and NIN (case-insensitive, trimmed); blank/unknown empty; missing q 400|-|-
E2E-Q-03|I|P0|GET /cases, GET /queues/{code}/cases|identifier masked|-|-
E2E-Q-04|I,E|P0|GET /cases/{id}|200 reporter, assignee, supervisor, admin, auditor; 404 district officer / unknown id|-|-
E2E-Q-05|I|P1|GET /cases?q=|submitter and district officer cannot find others' cases; legal officers can (searchAll)|-|-
E2E-Q-06|A,E|P1|GET /queues, GET /queues/{code}/cases|200; queue count equals paged total; queue lists differ by role|-|-
E2E-Q-07|D,E|P2|GET /queues/{code}/cases|size clamped 1..100, negative page -> 0, pages disjoint, size=abc 400|-|-
E2E-Q-08|I,C|P1|GET /queues/{code}/cases|404 unknown queue and queue not owned by the role|-|-
E2E-Q-09|A|P2|GET /queues, GET /cases/{id}|case visible in assignee's queues, status CLEARED after REJECT|-|-
E2E-Q-10|E,I|P2|GET /workflow|200 for authenticated, 401 anonymous|-|-
E2E-ASY-01|H,A|P0|timer job (cs_stage_record.due_at moved to the past)|case becomes AUTO_CANCELLED within 60 s|NOTICE stage CLOSED|event AUTO_EXPIRY_180 by system actor; outbox DEACTIVATE_ID + AUTO_CANCELLED
E2E-ASY-02|H,A|P0|timer job|case becomes NOTICE_ISSUED|INTERVIEW closed, NOTICE open with due_at, assignee is a legal officer|event AUTO_EXPIRY_30
E2E-ASY-03|H,C|P1|timer job|not-due and closed-stage timers do not fire in 25 s|status and event count unchanged|-
E2E-ASY-04|H,J|P1|timer job|fires exactly once|one AUTO_EXPIRY_180 event after 22 s more|-
E2E-ASY-05|H|P0|outbox poller|all rows SENT|attempts recorded, sent_at set, kind HOOK/NOTIFY, last_error null, unique dedupe_key|-
E2E-ASY-06|H,F|P1|database|duplicate dedupe_key rejected|-|-
E2E-ASY-07|H,F|P2|database|invalid state rejected by cs_outbox_state_check|-|-
E2E-ADM-01|I|P0|admin endpoints|403 for six non-admin roles, 401 anonymous|no change|-
E2E-ADM-02|A,F|P1|GET /admin/workflow/versions|200; exactly one ACTIVE; newest first|-|-
E2E-ADM-03|A,E|P1|POST /admin/workflow/validate|200 with no errors for the active definition; errors for empty/broken ones|nothing persisted|-
E2E-ADM-04|C,F|P1|POST /admin/workflow/drafts|422 INVALID_WORKFLOW|no version row created|-
E2E-ADM-04b|A|P1|POST /admin/workflow/validate|200 with NO error for a definition without queues (OBSERVATION / risk)|-|-
E2E-ADM-05|C|P1|POST /admin/workflow/{v}/publish, copy-to-draft|404 unknown; 409 NOT_A_DRAFT|-|-
E2E-ADM-06|A,F|P0|POST /admin/workflow/{v}/copy-to-draft, /publish|200|new version ACTIVE, previous RETIRED, old cases keep their version and still progress; side effect: adds one workflow version|-
E2E-ADM-07|A,C,F|P1|PUT /admin/ref-data/{type}/{code}, GET /ref-data/{type}|200/204 create, update, deactivate; 422 blank label / bad type; 400 bad JSON|row created then updated; inactive hidden from list|-
E2E-ADM-08|C|P3|GET /ref-data/{type}|200 empty list for unknown type|-|-
E2E-REP-01|I|P1|GET /reports/guest-token|401 anonymous, 403 submitter/legal officer/district officer|-|-
E2E-REP-02|A,L|P2|GET /reports/guest-token|permitted roles get 404 for an unlisted dashboard (or 503 when reports are off); never a token|-|-
E2E-REP-03|C|P3|GET /reports/guest-token|400 without dashboard|-|-
E2E-DB-01|F,L|P1|database|-|database and schema `cancellation`; no Flyway table, nothing in public; 8 tables, 6 reporting views, >= 113 reference rows, workflow v1 present|-
E2E-DB-02|F|P0|database|second open row for the same identifier rejected (uq_cs_case_open_id)|-|-
E2E-DB-03|F|P1|database|idempotency-key unique index present, one row per key|-|-
E2E-DB-04|F,L|P1|database|cs_case_event partitions: at least 12, incl. 6 months ahead|-|-
E2E-DB-05|F|P1|database|FKs stage_record/document -> case exist; none on outbox/events (documented gap); orphan stage rejected|-|-
E2E-DB-06|F|P2|database|application ids match CSP-yyyy-nnnnnnnnn and are unique|-|-
E2E-DB-07|F|P2|database|case version = number of applied actions|-|-
E2E-DB-08|F|P1|database|closed_at set iff status is CLEARED or REVERSAL_APPROVED|-|-
E2E-DB-09|I,F|P0|service log|expected: no NIN/AIN in the log (KNOWN DEFECT: Hibernate logs the unique-key detail)|-|-
E2E-DOC-12|A,F,G|P1|POST /documents, POST /cases, GET /documents/{id}/content|200 upload; 201 case; 200 download by the assignee|key staged/<id> before the case, cases/<case id>/<document id> after; state ATTACHED|-
E2E-GAP-01|A,F|P1|POST /cases/{id}/actions (ESCALATE, FORWARD_DISTRICT, SUBMIT_TO_LEGAL)|200 each|after the district outcome assigned_to = the supervisor who forwarded; owner_id unchanged|-
E2E-GAP-02|A,F|P1|POST /cases/{id}/actions (FORWARD_DISTRICT, SUBMIT_TO_LEGAL)|200 each|assigned_to = the owner who forwarded|-
E2E-GAP-03|A,H,F|P1|background job (unassigned-case pickup)|-|a case with no assignee gets one of the two Legal Officers within 90 s; status unchanged|event AUTO_ASSIGN by a system actor
E2E-GAP-04|A,F|P2|background job (unassigned-case pickup)|-|an assigned case keeps its assignee; no event added|-
E2E-GAP-05|F|P2|POST /cases|201|created_by = submitter id; created_by_name = the name returned by /me|-
E2E-FLT-01|K,J|P1|PostgreSQL stop/start|5xx without leaking driver details; recovers with no service restart|case intact after recovery|-
E2E-FLT-02|K|P2|Keycloak stop/start|previously issued token still accepted (200), no stack trace; new logins work after restart|-|-
E2E-FLT-03|K,H|P1|PostgreSQL restart|-|outbox rows delivered after restart; no duplicates|-
E2E-PERF-01|J|P2|GET /queues, /cases, /cases/{id} x40|200, p95 < 3 s (observed 383 ms)|-|-
E2E-PERF-02|J,H|P2|POST /cases x20 in parallel|all 201, 20 unique ids, assignment balanced (<= 4 apart), p95 < 8 s (observed 762 ms)|-|-
E2E-PERF-03|J,H|P2|outbox poller|20 cases fully delivered within 90 s|-|-
"""
PARAM_PREFIX = {}
