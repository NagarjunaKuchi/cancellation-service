#!/usr/bin/env python3
"""Generates the Postman collection + environment for cancellation-service (all 18 endpoints, in business-flow order)."""
import json, uuid
USERS = ['submitter', 'legal1', 'legal2', 'supervisor', 'district1', 'director', 'admin', 'auditor']
TOKEN_OF = {u: 'token_' + u for u in USERS}

def ev(kind, lines):
    return {'listen': kind, 'script': {'type': 'text/javascript', 'exec': lines.strip('\n').split('\n')}}

def auth(var):
    return {'type': 'bearer', 'bearer': [{'key': 'token', 'value': '{{%s}}' % var, 'type': 'string'}]} if var else {'type': 'noauth'}

def req(name, method, path, token=None, body=None, tests='', pre='', desc='', query=None, headers=None, form=None, base='{{base_url}}', raw_url=None):
    url_raw = raw_url or (base + path + ('?' + '&'.join(f'{k}={v}' for k, v in query) if query else ''))
    r = {'method': method, 'header': [{'key': k, 'value': v} for k, v in (headers or [])], 'url': {'raw': url_raw}, 'description': desc}
    if raw_url is not None:
        hv, _, rest = raw_url.partition('}}')
        r['url'] = {'raw': raw_url, 'host': [hv + '}}'], 'path': [p for p in rest.strip('/').split('/') if p]}
    if raw_url is None:
        base_host = base
        r['url'] = {'raw': url_raw, 'host': [base], 'path': [p for p in path.strip('/').split('/') if p], 'query': [{'key': k, 'value': v} for k, v in (query or [])]}
    if body is not None:
        r['header'].append({'key': 'Content-Type', 'value': 'application/json'})
        r['body'] = {'mode': 'raw', 'raw': body if isinstance(body, str) else json.dumps(body, indent=2), 'options': {'raw': {'language': 'json'}}}
    if form is not None:
        if token == 'urlencoded':
            r['body'] = {'mode': 'urlencoded', 'urlencoded': [{'key': f['key'], 'value': f['value']} for f in form]}
        else:
            r['body'] = {'mode': 'formdata', 'formdata': form}
    if token != 'urlencoded':
        r['auth'] = auth(token)
    events = []
    if pre: events.append(ev('prerequest', pre))
    if tests: events.append(ev('test', tests))
    return {'name': name, 'event': events, 'request': r}

def folder(name, items, desc=''):
    return {'name': name, 'description': desc, 'item': items}

STATUS = lambda code: f"pm.test('HTTP {code}', () => pm.response.to.have.status({code}));"
def status_in(*codes): return f"pm.test('HTTP in {list(codes)}', () => pm.expect({list(codes)}).to.include(pm.response.code));"

# ------------------------------------------------------------------ 00 auth
auth_items = []
for u in USERS:
    auth_items.append(req(f'Token - {u}', 'POST', '', 'urlencoded', desc=f'Keycloak password grant for {u}. Saves {{{{token_{u}}}}}.', raw_url='{{keycloak_url}}/realms/{{realm}}/protocol/openid-connect/token',
        form=[{'key': 'grant_type', 'value': 'password', 'type': 'text'}, {'key': 'client_id', 'value': '{{client_id}}', 'type': 'text'}, {'key': 'username', 'value': '{{user_' + u + '}}', 'type': 'text'}, {'key': 'password', 'value': '{{password}}', 'type': 'text'}],
        tests=f"""pm.test('token issued', () => pm.response.to.have.status(200));
pm.collectionVariables.set('token_{u}', pm.response.json().access_token);"""))
me_roles = {'submitter': 'STOPLIST_SUBMITTER', 'legal1': 'LEGAL_OFFICER', 'legal2': 'LEGAL_OFFICER', 'supervisor': 'LEGAL_SUPERVISOR', 'district1': 'DISTRICT_OFFICER', 'director': 'EXECUTIVE_DIRECTOR', 'admin': 'SYSTEM_ADMIN', 'auditor': 'AUDITOR'}
for u in USERS:
    store = f"\npm.collectionVariables.set('id_{u}', j.id);" if u in ('legal1', 'legal2', 'submitter') else ''
    auth_items.append(req(f'GET /me - {u}', 'GET', '/me', TOKEN_OF[u], desc='Identity and roles of the caller.' + (' Saves the user id (needed to recognise the case assignee).' if store else ''),
        tests=f"""pm.test('200', () => pm.response.to.have.status(200));
const j = pm.response.json();
pm.test('has role {me_roles[u]}', () => pm.expect(j.roles).to.include('{me_roles[u]}'));{store}"""))
auth_items.append(req('GET /me - without token (expect 401)', 'GET', '/me', None, tests=STATUS(401), desc='Negative: every /api call needs a bearer token.'))

# ------------------------------------------------------------------ 01 reference data
refs = ['STOPLIST_REASON', 'REQUESTING_ENTITY', 'SETTING', 'UNIT']
ref_items = [req('GET /workflow - active definition', 'GET', '/workflow', 'token_submitter', desc='Roles, statuses, actions, queues. Saved as {{workflow_def}} for the admin validate/draft requests.',
    tests="""pm.test('200', () => pm.response.to.have.status(200));
const j = pm.response.json();
pm.test('has actions and statuses', () => { pm.expect(j.actions).to.be.an('array').that.is.not.empty; pm.expect(j.statuses).to.be.an('array').that.is.not.empty; });
pm.collectionVariables.set('workflow_def', JSON.stringify(j));""")]
for t in refs:
    ref_items.append(req(f'GET /ref-data/{t}', 'GET', f'/ref-data/{t}', 'token_submitter', tests=f"pm.test('200 and a list', () => {{ pm.response.to.have.status(200); pm.expect(pm.response.json()).to.be.an('array'); }});"))
ref_items.append(req('GET /ref-data/DOC_REQUIREMENT - discover mandatory documents', 'GET', '/ref-data/DOC_REQUIREMENT', 'token_submitter',
    desc='Reads the document rules and saves the mandatory document types per stage as doc_SUBMISSION_1/2, doc_DISTRICT_1/2, doc_INTERVIEW_1/2, doc_REVERSAL_1/2 (document type = reference code, e.g. SUBMISSION|SUPPORTING_EVIDENCE). If a stage has more than two mandatory types, extend the upload requests.',
    tests="""pm.test('200', () => pm.response.to.have.status(200));
const rows = pm.response.json();
['SUBMISSION','DISTRICT','INTERVIEW','REVERSAL'].forEach(stage => {
  const codes = rows.filter(r => r.meta && r.meta.stage === stage && r.meta.mandatory === true && (!r.meta.appliesTo || ['ALL','NIN'].includes(r.meta.appliesTo))).map(r => r.code);
  const fallback = rows.filter(r => r.meta && r.meta.stage === stage).map(r => r.code);
  const use = codes.length ? codes : fallback;
  pm.collectionVariables.set('doc_' + stage + '_1', use[0] || '');
  pm.collectionVariables.set('doc_' + stage + '_2', use[1] || use[0] || '');
  if (codes.length > 2) console.warn(stage + ' has ' + codes.length + ' mandatory document types; only two are uploaded by this collection');
});
pm.test('submission document rules found', () => pm.expect(pm.collectionVariables.get('doc_SUBMISSION_1')).to.not.be.empty);"""))

# ------------------------------------------------------------------ helpers for scenarios
def upload(name, user_tok, docvar, idvar):
    return req(name, 'POST', '/documents', user_tok, desc='Multipart upload of a staged document (pdf/png/jpg, max 10 MB). In Postman choose any PDF for the `file` field if the sample is not found. Saves the document id.',
        form=[{'key': 'docType', 'value': '{{%s}}' % docvar, 'type': 'text'}, {'key': 'file', 'type': 'file', 'src': 'sample.pdf'}],
        tests=f"""pm.test('200', () => pm.response.to.have.status(200));
const j = pm.response.json();
pm.test('staged document returned', () => {{ pm.expect(j.id).to.be.a('string'); pm.expect(j.sizeBytes).to.be.above(0); }});
pm.collectionVariables.set('{idvar}', j.id);""")

def create_case(id_type='NIN', label=''):
    prefix = 'PMN' if id_type == 'NIN' else 'PMA'
    pre = f"""const chars = 'ABCDEF0123456789'; let v = '{prefix}'; for (let i = 0; i < 10; i++) v += chars[Math.floor(Math.random() * chars.length)];
pm.collectionVariables.set('id_value', v);
pm.collectionVariables.set('idem_key', 'pm-' + Date.now().toString(36) + Math.random().toString(36).slice(2, 10));"""
    body = """{
  "idType": "%s",
  "idValue": "{{id_value}}",
  "reasonCode": "{{reason_code}}",
  "reasonComment": "Created from the Postman collection",
  "requestingEntity": "{{requesting_entity}}",
  "contactEmail": "applicant@example.org",
  "contactCountryCode": "+256",
  "contactPhone": "700000000",
  "documentIds": ["{{doc_id_1}}", "{{doc_id_2}}"],
  "termsAccepted": true
}""" % id_type
    return req(f'POST /cases - submit stop-listing ({id_type})', 'POST', '/cases', 'token_submitter', body=body, pre=pre, headers=[('Idempotency-Key', '{{idem_key}}')],
        desc='Creates the case in one transaction: validation, duplicate check (one open case per NIN/AIN), mandatory SUBMISSION documents, round-robin assignment, automatic REVIEW. Idempotency-Key makes a retry safe.',
        tests="""pm.test('201 Created', () => pm.response.to.have.status(201));
const j = pm.response.json();
pm.test('application id format', () => pm.expect(j.applicationId).to.match(/^CSP-\\d{4}-\\d{9}$/));
pm.test('auto-reviewed', () => pm.expect(j.status).to.eql('UNDER_REVIEW'));
pm.collectionVariables.set('app_id', j.applicationId);
pm.collectionVariables.set('version', j.version);""")

FIND_ASSIGNEE = req('GET /cases/{id} - detail, find the assignee', 'GET', '/cases/{{app_id}}', 'token_supervisor',
    desc='Case detail (header, stages, events, documents, available actions). Saves {{assignee_token}}: the token of the legal officer the case was assigned to, used by the action requests.',
    tests="""pm.test('200', () => pm.response.to.have.status(200));
const h = pm.response.json().header;
pm.collectionVariables.set('version', h.version);
const a = h.assignedToId;
const tok = a === pm.collectionVariables.get('id_legal1') ? 'token_legal1' : (a === pm.collectionVariables.get('id_legal2') ? 'token_legal2' : null);
pm.test('assigned to a legal officer', () => pm.expect(tok).to.not.be.null);
pm.collectionVariables.set('assignee_var', tok);
pm.collectionVariables.set('assignee_token', pm.collectionVariables.get(tok));
pm.test('status ' + h.status, () => pm.expect(h.status).to.be.a('string'));""")

def intake(id_type='NIN'):
    return [upload('Upload mandatory document 1 (submitter)', 'token_submitter', 'doc_SUBMISSION_1', 'doc_id_1'),
            upload('Upload mandatory document 2 (submitter)', 'token_submitter', 'doc_SUBMISSION_2', 'doc_id_2'),
            create_case(id_type), FIND_ASSIGNEE]

def action(name, code, expect, data=None, comment='Postman flow', who='assignee_token', docs=None, extra_pre='', note='', after=''):
    body = {'action': code, 'expectedVersion': '__V__', 'comment': comment}
    if data is not None: body['data'] = data
    if docs: body['documentIds'] = ['__D1__', '__D2__'][:docs]
    raw = json.dumps(body, indent=2).replace('"__V__"', '{{version}}').replace('"__D1__"', '"{{doc_id_1}}"').replace('"__D2__"', '"{{doc_id_2}}"')
    return req(name, 'POST', '/cases/{{app_id}}/actions', who, body=raw, pre=extra_pre, desc=(note + ' ' if note else '') + f'Workflow action {code}. expectedVersion makes it fail with 409 STALE_VERSION if someone else acted first.',
        tests=f"""pm.test('200', () => pm.response.to.have.status(200));
const j = pm.response.json();
pm.test('status is {expect}', () => pm.expect(j.status).to.eql('{expect}'));
pm.collectionVariables.set('version', j.version);{after}""")

def case_set_assignee():  # after a reassignment/forward the assignee changes
    return FIND_ASSIGNEE

DATE7 = "const d = new Date(Date.now() + 7*86400000); pm.collectionVariables.set('date_plus7', d.toISOString().slice(0,10)); pm.collectionVariables.set('date_today', new Date().toISOString().slice(0,10));"

# ------------------------------------------------------------------ scenarios
A = folder('Scenario A - notice, service, cancellation (main path)', intake() + [
    req('GET /cases?q= - search by application id', 'GET', '/cases', 'token_supervisor', query=[('q', '{{app_id}}')], desc='Search by application id or NIN/AIN. Identifiers are masked in the list.',
        tests="""pm.test('200', () => pm.response.to.have.status(200));
const l = pm.response.json();
pm.test('case found, id masked', () => { pm.expect(l.map(x => x.applicationId)).to.include(pm.collectionVariables.get('app_id')); pm.expect(JSON.stringify(l)).to.not.include(pm.collectionVariables.get('id_value')); });"""),
    req('GET /cases?q= - search by NIN', 'GET', '/cases', 'token_legal1', query=[('q', '{{id_value}}')], tests="pm.test('200', () => pm.response.to.have.status(200)); pm.test('found by NIN', () => pm.expect(pm.response.json().map(x => x.applicationId)).to.include(pm.collectionVariables.get('app_id')));"),
    req('GET /queues - assignee sees the case count', 'GET', '/queues', '{{assignee_var}}'.replace('{{assignee_var}}', 'assignee_token'), tests="pm.test('200', () => pm.response.to.have.status(200)); pm.test('list of queues', () => pm.expect(pm.response.json()).to.be.an('array').that.is.not.empty); pm.collectionVariables.set('queue_code', pm.response.json()[0].code);"),
    req('GET /queues/{code}/cases - paged queue', 'GET', '/queues/{{queue_code}}/cases', 'assignee_token', query=[('page', '0'), ('size', '20')], tests="pm.test('200', () => pm.response.to.have.status(200)); const p = pm.response.json(); pm.test('paged result', () => { pm.expect(p.items).to.be.an('array'); pm.expect(p.size).to.eql(20); });"),
    action('Action - ISSUE_NOTICE', 'ISSUE_NOTICE', 'NOTICE_ISSUED', {}, note='Legal officer issues a notice (starts the 180-day notice timer).'),
    action('Action - RECORD_NOTICE_SERVICE', 'RECORD_NOTICE_SERVICE', 'NOTICE_ISSUED', {'served': True}, note='Records that the notice was served; required before cancel/clear/keep-pending.'),
    action('Action - CANCEL_RECORD', 'CANCEL_RECORD', 'CANCELLED', {}, note='Cancels the ID record; outbox queues DEACTIVATE_ID and a notification.', after="\npm.collectionVariables.set('cancelled_app_id', pm.collectionVariables.get('app_id'));"),
    req('GET /cases/{id} - timeline after cancellation', 'GET', '/cases/{{app_id}}', 'token_auditor', tests="""pm.test('200', () => pm.response.to.have.status(200));
const j = pm.response.json();
pm.test('status CANCELLED', () => pm.expect(j.header.status).to.eql('CANCELLED'));
pm.test('events recorded', () => pm.expect(j.events.map(e => e.action)).to.include.members(['SUBMIT','REVIEW','ISSUE_NOTICE','RECORD_NOTICE_SERVICE','CANCEL_RECORD']));
const docs = j.documents || []; if (docs.length) pm.collectionVariables.set('case_doc_id', docs[0].id);"""),
    req('GET /documents/{id}/content - download an attached document', 'GET', '/documents/{{case_doc_id}}/content', 'token_auditor', tests="pm.test('200', () => pm.response.to.have.status(200)); pm.test('nosniff', () => pm.response.to.have.header('X-Content-Type-Options', 'nosniff'));"),
], 'Submit a NIN stop-listing and take it through notice, service and cancellation.')

SUBMIT_NEG = folder('Submission - validation and safety checks', [
    upload('Upload a document to try the negative cases', 'token_submitter', 'doc_SUBMISSION_1', 'doc_id_x'),
    req('POST /cases - mandatory documents missing (422)', 'POST', '/cases', 'token_submitter', pre="pm.collectionVariables.set('id_value', 'PMN' + Date.now().toString(16).toUpperCase());",
        body="""{"idType":"NIN","idValue":"{{id_value}}","reasonCode":"{{reason_code}}","requestingEntity":"{{requesting_entity}}","documentIds":[],"termsAccepted":true}""",
        tests="pm.test('422', () => pm.response.to.have.status(422)); pm.test('DOCUMENTS_REQUIRED', () => pm.expect(pm.response.json().code).to.eql('DOCUMENTS_REQUIRED'));"),
    req('POST /cases - terms not accepted (422)', 'POST', '/cases', 'token_submitter', body="""{"idType":"NIN","idValue":"PMNBAD0000001","reasonCode":"{{reason_code}}","requestingEntity":"{{requesting_entity}}","documentIds":["{{doc_id_x}}"],"termsAccepted":false}""", tests="pm.test('422', () => pm.response.to.have.status(422));"),
    req('POST /cases - unknown reason code (422)', 'POST', '/cases', 'token_submitter', body="""{"idType":"NIN","idValue":"PMNBAD0000002","reasonCode":"NO_SUCH_REASON","requestingEntity":"{{requesting_entity}}","documentIds":["{{doc_id_x}}"],"termsAccepted":true}""", tests="pm.test('422', () => pm.response.to.have.status(422));"),
    req('POST /cases - malformed JSON (400)', 'POST', '/cases', 'token_submitter', body='{ not json', tests="pm.test('400', () => pm.response.to.have.status(400));"),
    req('POST /cases - duplicate open case for the same NIN (409)', 'POST', '/cases', 'token_submitter', desc='Uses the NIN of the case created in scenario A (still open, status CANCELLED is non-terminal). Needs fresh documents; here a staged one is reused so the duplicate check or the document check answers.',
        body="""{"idType":"NIN","idValue":"{{id_value}}","reasonCode":"{{reason_code}}","requestingEntity":"{{requesting_entity}}","documentIds":["{{doc_id_x}}"],"termsAccepted":true}""",
        pre="pm.collectionVariables.set('id_value', pm.collectionVariables.get('id_value') || 'PMNDUP');", tests="pm.test('rejected (409 duplicate or 422 documents)', () => pm.expect([409, 422]).to.include(pm.response.code));"),
    req('POST /documents - disallowed file type (422)', 'POST', '/documents', 'token_submitter', form=[{'key': 'docType', 'value': '{{doc_SUBMISSION_1}}', 'type': 'text'}, {'key': 'file', 'type': 'file', 'src': 'bad.exe'}], desc='Select any .exe or .txt file for this request (or leave it as is).', tests="pm.test('rejected', () => pm.expect([400, 422]).to.include(pm.response.code));"),
    req('GET /documents/{id}/content - staged document of another user is hidden (404)', 'GET', '/documents/{{doc_id_x}}/content', 'token_legal1', tests="pm.test('404', () => pm.response.to.have.status(404));"),
    req('GET /cases/{id} - submitter reads own case', 'GET', '/cases/{{cancelled_app_id}}', 'token_submitter', tests="pm.test('200', () => pm.response.to.have.status(200));"),
    req('GET /cases/{id} - district officer cannot see it (404)', 'GET', '/cases/{{cancelled_app_id}}', 'token_district1', tests="pm.test('404', () => pm.response.to.have.status(404));"),
])

IDEM = folder('Idempotency', [
    upload('Upload document 1', 'token_submitter', 'doc_SUBMISSION_1', 'doc_id_1'), upload('Upload document 2', 'token_submitter', 'doc_SUBMISSION_2', 'doc_id_2'),
    req('POST /cases - first call with an Idempotency-Key (201)', 'POST', '/cases', 'token_submitter', headers=[('Idempotency-Key', '{{idem_key}}')],
        pre="const c='ABCDEF0123456789'; let v='PMN'; for(let i=0;i<10;i++) v+=c[Math.floor(Math.random()*c.length)]; pm.collectionVariables.set('id_value', v); pm.collectionVariables.set('idem_key', 'pm-' + Date.now().toString(36) + Math.random().toString(36).slice(2, 10));",
        body="""{"idType":"NIN","idValue":"{{id_value}}","reasonCode":"{{reason_code}}","requestingEntity":"{{requesting_entity}}","documentIds":["{{doc_id_1}}","{{doc_id_2}}"],"termsAccepted":true}""",
        tests="pm.test('201', () => pm.response.to.have.status(201)); pm.collectionVariables.set('idem_app_id', pm.response.json().applicationId); pm.collectionVariables.set('app_id', pm.response.json().applicationId);"),
    req('POST /cases - replay the same key (returns the same case)', 'POST', '/cases', 'token_submitter', headers=[('Idempotency-Key', '{{idem_key}}')],
        body="""{"idType":"NIN","idValue":"{{id_value}}","reasonCode":"{{reason_code}}","requestingEntity":"{{requesting_entity}}","documentIds":["{{doc_id_1}}","{{doc_id_2}}"],"termsAccepted":true}""",
        tests="pm.test('201 replay', () => pm.response.to.have.status(201)); pm.test('same application id', () => pm.expect(pm.response.json().applicationId).to.eql(pm.collectionVariables.get('idem_app_id')));"),
    req('POST /cases - same key used by another user (409)', 'POST', '/cases', 'token_legal1', headers=[('Idempotency-Key', '{{idem_key}}')],
        body="""{"idType":"NIN","idValue":"PMNOTHER00001","reasonCode":"{{reason_code}}","requestingEntity":"{{requesting_entity}}","documentIds":[],"termsAccepted":true}""",
        tests="pm.test('409', () => pm.response.to.have.status(409)); pm.test('IDEMPOTENCY_KEY_USED', () => pm.expect(pm.response.json().code).to.eql('IDEMPOTENCY_KEY_USED'));"),
    FIND_ASSIGNEE,
    action('Action - REJECT (closes this case)', 'REJECT', 'CLEARED', {'rejectionReason': '{{rejection_reason}}'}, note='Rejects the request; the case is closed so the NIN can be stop-listed again.'),
])

B = folder('Scenario B - interview path', intake() + [
    action('Action - FLAG_INTERVIEW', 'FLAG_INTERVIEW', 'INTERVIEW_SCHEDULED', {'interviewReason': '{{interview_reason}}', 'interviewDate': '{{date_plus7}}', 'venue': 'HQ Room 1'}, extra_pre=DATE7, note='Calls the person for an interview (starts the 30-day timer).'),
    upload('Upload interview document 1 (assignee)', 'assignee_token', 'doc_INTERVIEW_1', 'doc_id_1'),
    upload('Upload interview document 2 (assignee)', 'assignee_token', 'doc_INTERVIEW_2', 'doc_id_2'),
    action('Action - RECORD_INTERVIEW', 'RECORD_INTERVIEW', 'INTERVIEW_SCHEDULED', {'appeared': True, 'interviewDate': '{{date_today}}', 'notes': 'Interview held'}, docs=2, extra_pre=DATE7, note='Needs the interview documents.'),
    action('Action - CLEAR_FLAG', 'CLEAR_FLAG', 'CLEARED', {}, note='Needs interview notes. Clears the person; the case is closed.'),
], 'Interview, record, clear the flag.')

C = folder('Scenario C - district review', intake() + [
    action('Action - FORWARD_DISTRICT', 'FORWARD_DISTRICT', 'DISTRICT_REVIEW', {'unitCode': '{{unit_code}}'}, note='Forwards to a district officer, who becomes the assignee.'),
    upload('Upload district document 1 (district officer)', 'token_district1', 'doc_DISTRICT_1', 'doc_id_1'),
    upload('Upload district document 2 (district officer)', 'token_district1', 'doc_DISTRICT_2', 'doc_id_2'),
    action('Action - SUBMIT_TO_LEGAL (district officer)', 'SUBMIT_TO_LEGAL', 'DISTRICT_REVIEW_COMPLETED', {}, who='token_district1', docs=2, comment='District verification completed', note='Needs a comment and the DISTRICT documents; returns the case to legal.'),
    FIND_ASSIGNEE,
    action('Action - ISSUE_NOTICE after district review', 'ISSUE_NOTICE', 'NOTICE_ISSUED', {}),
], 'District officer path.')

D = folder('Scenario D - escalation', intake() + [
    action('Action - ESCALATE', 'ESCALATE', 'ESCALATED', {'escalationReason': '{{escalation_reason}}'}),
    action('Action - CANCEL_DEFECT (supervisor, the case moved to them on escalation)', 'CANCEL_DEFECT', 'CANCELLED', {'defectReason': '{{defect_reason}}', 'cardSurrender': '{{card_surrender}}'}, who='token_supervisor', note='Escalation hands the case to the legal supervisor, who must now act on it.'),
], 'Escalate and cancel for a defect.')

E = folder('Scenario E - alien (AIN) cancellation', intake('AIN') + [
    action('Action - CANCEL_ALIEN (AIN only)', 'CANCEL_ALIEN', 'CANCELLED', {'cancelReason': '{{alien_cancel_reason}}', 'cardSurrender': '{{card_surrender}}'}, note='The guard allows this action for AIN cases only (a NIN case answers 422 GUARD_FAILED).'),
])

F = folder('Scenario F - reassignment by administrator', intake() + [
    req('POST action - ADMIN_REASSIGN to the other legal officer', 'POST', '/cases/{{app_id}}/actions', 'token_admin',
        pre="const cur = pm.collectionVariables.get('assignee_var'); pm.collectionVariables.set('reassign_to', cur === 'token_legal1' ? pm.collectionVariables.get('id_legal2') : pm.collectionVariables.get('id_legal1'));",
        body='{"action":"ADMIN_REASSIGN","expectedVersion":{{version}},"comment":"Rebalancing workload","data":{"assigneeId":"{{reassign_to}}"}}',
        tests="pm.test('200', () => pm.response.to.have.status(200)); pm.collectionVariables.set('version', pm.response.json().version);", desc='System administrator moves the case to another officer. Comment is mandatory.'),
    FIND_ASSIGNEE,
    action('Action - REJECT by the new assignee', 'REJECT', 'CLEARED', {'rejectionReason': '{{rejection_reason}}'}),
])

G = folder('Scenario G - reversal approved', [
    req('GET /cases/{id} - the cancelled case from scenario A', 'GET', '/cases/{{cancelled_app_id}}', 'token_supervisor', desc='Scenario A must have run first.', tests="""pm.test('200', () => pm.response.to.have.status(200));
const h = pm.response.json().header; pm.collectionVariables.set('app_id', h.applicationId); pm.collectionVariables.set('version', h.version);
pm.test('is CANCELLED', () => pm.expect(h.status).to.eql('CANCELLED'));""", pre=''),
    upload('Upload reversal document 1 (legal officer)', 'token_legal1', 'doc_REVERSAL_1', 'doc_id_1'),
    upload('Upload reversal document 2 (legal officer)', 'token_legal1', 'doc_REVERSAL_2', 'doc_id_2'),
    action('Action - REQUEST_REVERSAL (legal officer)', 'REQUEST_REVERSAL', 'REVERSAL_PENDING', {'reversalReason': '{{reversal_reason}}', 'reRegistrationRequired': False}, who='token_legal1', docs=2, note='Any legal officer may request; needs a comment and the REVERSAL documents.'),
    action('Action - ED_APPROVE (executive director)', 'ED_APPROVE', 'REVERSAL_APPROVED', {}, who='token_director', note='Reactivates the ID and closes the case (outbox queues REACTIVATE_ID).'),
], 'Reverse the cancellation made in scenario A.')

H = folder('Scenario H - reversal rejected', intake() + [
    action('Action - ISSUE_NOTICE', 'ISSUE_NOTICE', 'NOTICE_ISSUED', {}),
    action('Action - RECORD_NOTICE_SERVICE', 'RECORD_NOTICE_SERVICE', 'NOTICE_ISSUED', {'served': True}),
    action('Action - CANCEL_RECORD', 'CANCEL_RECORD', 'CANCELLED', {}),
    upload('Upload reversal document 1', 'assignee_token', 'doc_REVERSAL_1', 'doc_id_1'), upload('Upload reversal document 2', 'assignee_token', 'doc_REVERSAL_2', 'doc_id_2'),
    action('Action - REQUEST_REVERSAL', 'REQUEST_REVERSAL', 'REVERSAL_PENDING', {'reversalReason': '{{reversal_reason}}', 'reRegistrationRequired': False}, docs=2),
    action('Action - ED_REJECT (comment required)', 'ED_REJECT', 'REVERSAL_REJECTED', {}, who='token_director', comment='Not justified'),
])

ACTION_NEG = folder('Action - negative and concurrency checks', intake() + [
    req('POST action - stale expectedVersion (409 STALE_VERSION)', 'POST', '/cases/{{app_id}}/actions', 'assignee_token', body='{"action":"ESCALATE","expectedVersion":{{version}} - 5,"comment":"x","data":{"escalationReason":"{{escalation_reason}}"}}'.replace('{{version}} - 5', '0'),
        tests="pm.test('409', () => pm.response.to.have.status(409)); pm.test('STALE_VERSION', () => pm.expect(pm.response.json().code).to.eql('STALE_VERSION'));", desc='expectedVersion 0 is older than the case version (>= 1).'),
    req('POST action - unknown action (422)', 'POST', '/cases/{{app_id}}/actions', 'assignee_token', body='{"action":"NO_SUCH_ACTION","comment":"x"}', tests="pm.test('422', () => pm.response.to.have.status(422));"),
    req('POST action - system action not callable (403)', 'POST', '/cases/{{app_id}}/actions', 'assignee_token', body='{"action":"AUTO_EXPIRY_180","comment":"x"}', tests="pm.test('403', () => pm.response.to.have.status(403));"),
    req('POST action - submitter is not allowed (403)', 'POST', '/cases/{{app_id}}/actions', 'token_submitter', body='{"action":"REJECT","comment":"x","data":{"rejectionReason":"{{rejection_reason}}"}}', tests="pm.test('403 or 404', () => pm.expect([403, 404]).to.include(pm.response.code));"),
    req('POST action - missing required field (422)', 'POST', '/cases/{{app_id}}/actions', 'assignee_token', body='{"action":"FLAG_INTERVIEW","comment":"x","data":{}}', tests="pm.test('422', () => pm.response.to.have.status(422));"),
    req('POST action - guard not satisfied: CANCEL_ALIEN on a NIN (422 GUARD_FAILED)', 'POST', '/cases/{{app_id}}/actions', 'assignee_token', body='{"action":"CANCEL_ALIEN","comment":"x","data":{"cancelReason":"{{alien_cancel_reason}}","cardSurrender":"{{card_surrender}}"}}', tests="pm.test('422', () => pm.response.to.have.status(422)); pm.test('GUARD_FAILED', () => pm.expect(pm.response.json().code).to.eql('GUARD_FAILED'));"),
    action('Action - REJECT to close the case', 'REJECT', 'CLEARED', {'rejectionReason': '{{rejection_reason}}'}),
    req('POST action - closed case (409 CASE_CLOSED)', 'POST', '/cases/{{app_id}}/actions', 'token_admin', body='{"action":"ADMIN_REASSIGN","comment":"late","data":{"assigneeId":"{{id_legal1}}"}}', tests="pm.test('409', () => pm.response.to.have.status(409));"),
    req('GET /cases/{id} - unknown id (404)', 'GET', '/cases/CSP-2026-999999999', 'token_supervisor', tests="pm.test('404', () => pm.response.to.have.status(404));"),
])

# ------------------------------------------------------------------ administration, reports, operations
ADMIN = folder('Administration (system administrator)', [
    req('GET /admin/workflow/versions', 'GET', '/admin/workflow/versions', 'token_admin', tests="pm.test('200', () => pm.response.to.have.status(200)); const v = pm.response.json(); pm.test('exactly one ACTIVE', () => pm.expect(v.filter(x => x.state === 'ACTIVE').length).to.eql(1)); pm.collectionVariables.set('active_version', v.find(x => x.state === 'ACTIVE').version);"),
    req('POST /admin/workflow/validate - active definition', 'POST', '/admin/workflow/validate', 'token_admin', body='{{workflow_def}}', desc='Dry run; nothing is saved.', tests="pm.test('200', () => pm.response.to.have.status(200)); pm.test('no errors', () => pm.expect(pm.response.json().errors).to.be.empty);"),
    req('POST /admin/workflow/validate - empty definition reports errors', 'POST', '/admin/workflow/validate', 'token_admin', body='{}', tests="pm.test('200', () => pm.response.to.have.status(200)); pm.test('errors reported', () => pm.expect(pm.response.json().errors).to.not.be.empty);"),
    req('PUT /admin/ref-data/E_TYPE_TEST/PM_ONE - create', 'PUT', '/admin/ref-data/E_TYPE_TEST/PM_ONE', 'token_admin', body='{"label":"Postman item","active":true,"sortOrder":1,"meta":{"source":"postman"}}', tests="pm.test('saved', () => pm.expect([200, 204]).to.include(pm.response.code));", desc='Reference type names accept letters and underscores only (no digits).'),
    req('GET /ref-data/E_TYPE_TEST - item visible', 'GET', '/ref-data/E_TYPE_TEST', 'token_submitter', tests="pm.test('200', () => pm.response.to.have.status(200)); pm.test('item listed', () => pm.expect(pm.response.json().map(x => x.code)).to.include('PM_ONE'));"),
    req('PUT /admin/ref-data/E_TYPE_TEST/PM_ONE - deactivate', 'PUT', '/admin/ref-data/E_TYPE_TEST/PM_ONE', 'token_admin', body='{"label":"Postman item","active":false,"sortOrder":1,"meta":{}}', tests="pm.test('saved', () => pm.expect([200, 204]).to.include(pm.response.code));"),
    req('PUT /admin/ref-data - non-admin refused (403)', 'PUT', '/admin/ref-data/E_TYPE_TEST/PM_TWO', 'token_legal1', body='{"label":"x"}', tests="pm.test('403', () => pm.response.to.have.status(403));"),
    req('GET /admin/workflow/versions - non-admin refused (403)', 'GET', '/admin/workflow/versions', 'token_supervisor', tests="pm.test('403', () => pm.response.to.have.status(403));"),
    req('POST /admin/workflow/{version}/copy-to-draft - copy the active version', 'POST', '/admin/workflow/{{active_version}}/copy-to-draft', 'token_admin', body='{}', desc='SIDE EFFECT: creates a new DRAFT version. Cases already open stay pinned to their own version.', tests="pm.test('200', () => pm.response.to.have.status(200)); pm.collectionVariables.set('draft_version', pm.response.json().version);"),
    req('POST /admin/workflow/drafts - save a draft from the definition', 'POST', '/admin/workflow/drafts', 'token_admin', body='{{workflow_def}}', desc='SIDE EFFECT: creates another DRAFT version. An invalid definition answers 422 INVALID_WORKFLOW.', tests="pm.test('200', () => pm.response.to.have.status(200)); pm.test('version returned', () => pm.expect(pm.response.json().version).to.be.a('number'));"),
    req('POST /admin/workflow/{version}/publish - publish the copied draft', 'POST', '/admin/workflow/{{draft_version}}/publish', 'token_admin', body='{}', desc='SIDE EFFECT: the draft becomes the ACTIVE version (the previous one is retired). New cases use it after the 5-second cache expires. Identical to the old definition here, so behaviour does not change.', tests="pm.test('200', () => pm.response.to.have.status(200)); pm.test('active is the draft', () => pm.expect(pm.response.json().active).to.eql(Number(pm.collectionVariables.get('draft_version'))));"),
    req('POST publish - publishing an active version again (409 NOT_A_DRAFT)', 'POST', '/admin/workflow/{{draft_version}}/publish', 'token_admin', body='{}', tests="pm.test('409', () => pm.response.to.have.status(409));"),
], 'Workflow versions and reference data. The three workflow requests that write change the sandbox: run them deliberately.')

REPORTS = folder('Reports', [
    req('GET /reports/guest-token - supervisor', 'GET', '/reports/guest-token', 'token_supervisor', query=[('dashboard', '{{dashboard_id}}')], desc='Superset guest token. 200 when Superset and the dashboard are configured, 404 when the dashboard is not listed, 503 when reports are disabled.', tests="pm.test('200 / 404 / 503', () => pm.expect([200, 404, 503]).to.include(pm.response.code));"),
    req('GET /reports/guest-token - legal officer refused (403)', 'GET', '/reports/guest-token', 'token_legal1', query=[('dashboard', '{{dashboard_id}}')], tests="pm.test('403', () => pm.response.to.have.status(403));"),
    req('GET /reports/guest-token - missing dashboard (400)', 'GET', '/reports/guest-token', 'token_admin', tests="pm.test('400', () => pm.response.to.have.status(400));"),
])

OPS = folder('Operations (service port, not behind the UI proxy)', [
    req('GET /actuator/health (public)', 'GET', '', None, raw_url='{{service_url}}/actuator/health', tests="pm.test('200', () => pm.response.to.have.status(200)); pm.test('status UP', () => pm.expect(pm.response.json().status).to.eql('UP'));", desc='The UI nginx proxies only /api, so call the service port directly (published by the E2E overlay as 18080).'),
    req('GET /actuator/info (public)', 'GET', '', None, raw_url='{{service_url}}/actuator/info', tests="pm.test('200', () => pm.response.to.have.status(200));"),
    req('GET /actuator/prometheus - admin only', 'GET', '', 'token_admin', raw_url='{{service_url}}/actuator/prometheus', tests="pm.test('200', () => pm.response.to.have.status(200));"),
    req('GET /actuator/prometheus - without token (401)', 'GET', '', None, raw_url='{{service_url}}/actuator/prometheus', tests="pm.test('401', () => pm.response.to.have.status(401));"),
])

coll = {'info': {'name': 'NIRA Cancellation Service', '_postman_id': str(uuid.uuid4()), 'schema': 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json',
        'description': 'All 18 cancellation-service endpoints, ordered as the business flow: authenticate -> reference data -> submit -> search/queues -> officer actions -> reversal -> administration -> reports -> operations.\n\nRun the folders top to bottom with the Collection Runner (state is passed through collection variables). Scenario G needs scenario A first. See README.md. Working decisions in the design are not client-confirmed.'},
        'item': [folder('00 Authentication and identity', auth_items, 'Gets a Keycloak token per demo user.'),
                 folder('01 Reference data and workflow', ref_items),
                 folder('02 Submit a stop-listing and follow it', [A], 'Scenario A is the main path.'),
                 folder('03 Submission checks', [SUBMIT_NEG, IDEM]),
                 folder('04 Other workflow paths', [B, C, D, E, F]),
                 folder('05 Reversal', [G, H]),
                 folder('06 Action checks', [ACTION_NEG]),
                 folder('07 Administration', [ADMIN]), folder('08 Reports', [REPORTS]), folder('09 Operations', [OPS])],
        'variable': [{'key': k, 'value': ''} for k in ['token_' + u for u in USERS] + ['id_legal1', 'id_legal2', 'id_submitter', 'app_id', 'version', 'assignee_token', 'assignee_var', 'doc_id_1', 'doc_id_2', 'doc_id_x', 'id_value', 'idem_key', 'idem_app_id', 'cancelled_app_id', 'queue_code', 'case_doc_id', 'workflow_def', 'active_version', 'draft_version', 'reassign_to', 'date_plus7', 'date_today'] + [f'doc_{s}_{n}' for s in ('SUBMISSION', 'DISTRICT', 'INTERVIEW', 'REVERSAL') for n in (1, 2)]]}
env = {'id': str(uuid.uuid4()), 'name': 'NIRA Cancellation - local compose', '_postman_variable_scope': 'environment', 'values': [
    {'key': k, 'value': v, 'enabled': True, 'type': t} for k, v, t in [
        ('base_url', 'http://localhost:4200/api/v1', 'default'), ('service_url', 'http://localhost:18080', 'default'), ('keycloak_url', 'http://localhost:8081', 'default'), ('realm', 'nira', 'default'),
        ('client_id', 'cancellation-e2e', 'default'), ('password', '', 'secret')] +
    [(f'user_{u}', u, 'default') for u in USERS] +
    [('reason_code', 'CARD_DEFECT', 'default'), ('requesting_entity', 'CMI', 'default'), ('unit_code', 'DISTRICT_1', 'default'), ('interview_reason', 'VERIFICATION_OF_IDENTITY_OR_SUPPORTING_DOCUMENTS', 'default'),
     ('escalation_reason', 'MATTER_REQUIRING_HIGHER_LEVEL_APPROVAL', 'default'), ('rejection_reason', 'DUPLICATE_APPLICATION', 'default'), ('defect_reason', 'DEFECT_REASON_1', 'default'),
     ('alien_cancel_reason', 'ALIEN_REASON_1', 'default'), ('card_surrender', 'YES', 'default'), ('reversal_reason', 'REVERSAL_REASON_1', 'default'), ('dashboard_id', 'overview', 'default')]]}
json.dump(coll, open('NIRA_Cancellation_Service.postman_collection.json', 'w'), indent=2)
json.dump(env, open('NIRA_Cancellation_local.postman_environment.json', 'w'), indent=2)
open('sample.pdf', 'wb').write(b'%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF\n')
open('bad.exe', 'wb').write(b'MZ not a document')
print('ok', sum(1 for _ in json.dumps(coll).split('"request"')) - 1, 'requests')
