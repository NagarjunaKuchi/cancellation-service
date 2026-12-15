#!/usr/bin/env python3
"""Builds NIRA_Cancellation_E2E_Test_Catalog.xlsx from the same data as the Markdown documents. Usage: build_xlsx.py <e2e-dir>"""
import sys, os, runpy, io, contextlib
E = sys.argv[1] if len(sys.argv) > 1 else '.'
sys.argv = ['build_docs.py', E]
with contextlib.redirect_stdout(io.StringIO()):
    g = runpy.run_path(os.path.join(E, 'tools/build_docs.py'))
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment
from openpyxl.utils import get_column_letter
F = 'Arial'
wb = Workbook()
def sheet(ws, head, rows, widths):
    ws.append(head)
    for r in rows: ws.append(list(r))
    for c in ws[1]: c.font = Font(name=F, bold=True, color='FFFFFF'); c.fill = PatternFill('solid', start_color='1F3864'); c.alignment = Alignment(wrap_text=True, vertical='top')
    for row in ws.iter_rows(min_row=2):
        for c in row: c.font = Font(name=F, size=10); c.alignment = Alignment(wrap_text=True, vertical='top')
    for i, wd in enumerate(widths, 1): ws.column_dimensions[get_column_letter(i)].width = wd
    ws.freeze_panes = 'A2'; ws.auto_filter.ref = ws.dimensions
CF, cat, EXP = g['CF'], g['cat'], g['EXP']
ws = wb.active; ws.title = 'Test cases'
sheet(ws, ['ID','Module','Feature','Scenario','Test type','Priority','Preconditions','Test data','Execution steps','API / component','Expected HTTP','Expected DB state','Expected events','Cleanup','Automation status','Last result','Executions'],
      [(f['id'],f['module'],f['feature'],f['scenario'],f['ttype'],f['prio'],f['pre'],f['data'],f['steps'],f['api'],f['http'],f['db'],f['ev'],f['clean'],f['auto'],f['result'],f['execs']) for f in CF],
      [13,18,28,60,24,8,40,34,50,30,40,40,40,34,26,18,10])
n = len(CF) + 1
sm = wb.create_sheet('Summary', 0)
rows = [('Automated test methods', f'=COUNTA(\'Test cases\'!A2:A{n})'), ('Executions (sum)', f'=SUM(\'Test cases\'!Q2:Q{n})'),
        ('Methods PASS', f'=COUNTIF(\'Test cases\'!P2:P{n},"PASS")'), ('Methods FAIL (known defect)', f'=COUNTIF(\'Test cases\'!P2:P{n},"FAIL (known defect)")'),
        ('Methods FAIL (unexpected)', f'=COUNTIF(\'Test cases\'!P2:P{n},"FAIL")'), ('Methods not run / skipped', f'=COUNTIF(\'Test cases\'!P2:P{n},"NOT RUN")+COUNTIF(\'Test cases\'!P2:P{n},"SKIPPED")'),
        ('Priority P0', f'=COUNTIF(\'Test cases\'!F2:F{n},"P0")'), ('Priority P1', f'=COUNTIF(\'Test cases\'!F2:F{n},"P1")'), ('Priority P2', f'=COUNTIF(\'Test cases\'!F2:F{n},"P2")'), ('Priority P3', f'=COUNTIF(\'Test cases\'!F2:F{n},"P3")'),
        ('Scenarios not automated', len(g['NOT_AUTOMATED'])), ('Source', 'Generated from Java sources and surefire XML by e2e/tools; see docs/09-test-execution-report.md')]
sheet(sm, ['Metric', 'Value'], rows, [40, 70])
sheet(wb.create_sheet('Traceability - endpoints'), ['Method','Path','Controller','Purpose','Authorisation','Persistence','Tests'], [(m,p,c,pu,a,t,', '.join(ts)) for m,p,c,pu,a,t,ts in g['ENDP']], [8,44,18,40,36,36,70])
sheet(wb.create_sheet('Traceability - features'), ['Feature','Description','Tests'], [(a,b,', '.join(sorted(set(c)))) for a,b,c in g['FEATURES']], [9,50,100])
sheet(wb.create_sheet('Workflow actions'), ['Action','Executed events (evidence)','E2E classes referencing it'], [(a, g['ev_actions'].get(a, 0), ', '.join(g['act_refs'](a)) or 'none') for a in g['actions']], [28,22,60])
sheet(wb.create_sheet('Defects'), ['ID','Severity','Description','Test','Impact','Suggested direction'], g['DEFECTS'], [8,10,70,14,50,50])
sheet(wb.create_sheet('Risks'), ['ID','Rating','Description','Evidence','Suggested direction'], g['RISKS'], [8,14,80,26,50])
sheet(wb.create_sheet('Not automated'), ['ID','Scenario','Reason','How to cover'], g['NOT_AUTOMATED'], [10,60,60,50])
sheet(wb.create_sheet('Gaps'), ['ID','Kind','Gap','Suggestion'], g['GAPS'], [8,18,80,50])
out = os.path.join(E, 'docs/NIRA_Cancellation_E2E_Test_Catalog.xlsx'); wb.save(out); print('wrote', out)
