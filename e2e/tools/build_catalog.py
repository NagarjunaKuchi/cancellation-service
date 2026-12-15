#!/usr/bin/env python3
"""Builds the machine-checked test catalogue from the Java sources and the surefire XML of each run profile.
Usage: build_catalog.py <e2e-dir> <results-dir>   (results-dir holds default/ defect/ perf/ fault/ subfolders of TEST-*.xml)
Writes catalog.json next to the docs. Nothing is invented: IDs/titles/tags come from the code, outcomes from the XML."""
import re, sys, glob, json, os, xml.etree.ElementTree as ET
e2e, res = sys.argv[1], sys.argv[2]
src = os.path.join(e2e, 'src/test/java/ug/go/nira/cancellation/e2e')
cases = []
for f in sorted(glob.glob(src + '/*E2E.java')):
    cls = os.path.basename(f)[:-5]
    txt = open(f, encoding='utf-8').read()
    head = txt[:re.search(r'\bclass\s+' + cls, txt).start()]
    class_tags = re.findall(r'@Tag\("([^"]+)"\)', head)
    for m in re.finditer(r'(?:@DisplayName\(|name\s*=\s*)"(E2E-[A-Z]+-[0-9a-z]+) (.*?)"\s*\)', txt):
        rest = txt[m.end():]
        mm = re.search(r'void\s+(\w+)\s*\(', rest)
        # annotations between this DisplayName/ParameterizedTest and the method declaration
        before = txt[max(0, txt.rfind('\n', 0, txt.rfind('\n', 0, m.start()))):m.end() + mm.start()]
        tags = re.findall(r'@Tag\("([^"]+)"\)', before)
        cases.append(dict(id=m.group(1), title=m.group(2).replace('{0}', '<param>'), cls=cls, method=mm.group(1),
                          tags=sorted(set(class_tags + tags)), param=('@ParameterizedTest' in before), outcomes={}))
byk = {(c['cls'], c['method']): c for c in cases}
for prof in ('default', 'defect', 'perf', 'fault'):
    for f in glob.glob(os.path.join(res, prof, 'TEST-*.xml')):
        for tc in ET.parse(f).getroot().iter('testcase'):
            cls = tc.get('classname').split('.')[-1]; meth = re.sub(r'\(.*$', '', tc.get('name')); meth = re.sub(r'\[.*$', '', meth)
            c = byk.get((cls, meth))
            if not c: print('WARN no catalogue entry for', cls, tc.get('name'), file=sys.stderr); continue
            o = c['outcomes'].setdefault(prof, dict(pass_=0, fail=0, error=0, skipped=0))
            if tc.find('failure') is not None: o['fail'] += 1
            elif tc.find('error') is not None: o['error'] += 1
            elif tc.find('skipped') is not None: o['skipped'] += 1
            else: o['pass_'] += 1
ids = [c['id'] for c in cases]
dups = {i for i in ids if ids.count(i) > 1}
assert not dups, f'duplicate test IDs: {dups}'
json.dump(cases, open(os.path.join(e2e, 'docs/catalog.json'), 'w'), indent=1)
print(len(cases), 'test methods catalogued')
