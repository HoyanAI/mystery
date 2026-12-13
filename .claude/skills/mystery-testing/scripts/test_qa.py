"""Behavioral checks for ledger integrity and test selection, not browser/product tests."""
import contextlib
import http.server
import importlib.util
import io
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import threading
from types import SimpleNamespace as NS
import unittest

spec = importlib.util.spec_from_file_location('qa', Path(__file__).with_name('qa.py'))
qa = importlib.util.module_from_spec(spec)
spec.loader.exec_module(qa)
sys.path.insert(0, str(Path(__file__).parent))
sys.dont_write_bytecode = True
import sparkone_api

REAL_CHECKLIST = Path(__file__).resolve().parents[4] / qa.CHECKLIST

def plan_args(repo, out, **kw):
    base = dict(repo=repo, base='HEAD', cases=None, suites=None, tier=None, full=False,
                checklist=qa.CHECKLIST, scope='test only', out=out)
    base.update(kw)
    return NS(**base)

class CoverageTests(unittest.TestCase):
    def test_every_active_checklist_case_is_classified_once(self):
        rows = qa.parse_checklist(REAL_CHECKLIST)
        self.assertEqual(len(rows), 117)
        self.assertEqual(qa.validate_coverage(qa.load_coverage(), rows), [])

    def test_merged_case_has_no_independent_check(self):
        coverage = qa.load_coverage()
        placed = {e['id'] for s in coverage['suites'] for e in s['cases']}
        self.assertFalse(placed & set(coverage['merged']))

    def test_tiers_run_core_before_edge(self):
        tiers = [s['tier'] for s in qa.load_coverage()['suites']]
        self.assertEqual(tiers, sorted(tiers))

    def test_paths_select_expected_suites(self):
        hits, unknown = qa.impacted(['sparkone-modules/sparkone-system/src/main/java/A.java', 'mystery.bin'])
        self.assertIn('I1-IDENTITY', hits)
        self.assertEqual(unknown, ['mystery.bin'])

    def test_test_only_change_selects_no_suite(self):
        hits, unknown = qa.impacted(['sparkone-modules/sparkone-system/src/test/java/ATest.java'])
        self.assertEqual((hits, unknown), ({}, []))

class EventLockTests(unittest.TestCase):
    def test_another_process_cannot_append_while_locked(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'events.jsonl'
            probe = '''
import os, sys
with open(sys.argv[1], 'a+', encoding='utf-8') as f:
    f.seek(0)
    try:
        if os.name == 'nt':
            import msvcrt
            msvcrt.locking(f.fileno(), msvcrt.LK_NBLCK, 1)
        else:
            import fcntl
            fcntl.flock(f, fcntl.LOCK_EX | fcntl.LOCK_NB)
    except OSError:
        sys.exit(2)
'''
            with qa.locked_events(path) as stream:
                result = subprocess.run([sys.executable, '-c', probe, str(path)], timeout=10)
                self.assertEqual(result.returncode, 2)
                stream.write('{"attempt": 1}\n')
                stream.flush()
            result = subprocess.run([sys.executable, '-c', probe, str(path)], timeout=10)
            self.assertEqual(result.returncode, 0)
            self.assertEqual(path.read_text(encoding='utf-8'), '{"attempt": 1}\n')

class LedgerTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.base = Path(self.temp.name)
        self.repo = self.base / 'repo'
        (self.repo / Path(qa.CHECKLIST).parent).mkdir(parents=True)
        shutil.copy(REAL_CHECKLIST, self.repo / qa.CHECKLIST)
        self.git('init', '-q')
        self.git('config', 'user.email', 'qa@example.invalid')
        self.git('config', 'user.name', 'QA test')
        (self.repo / 'app.txt').write_text('baseline')
        self.git('add', '.')
        self.git('commit', '-qm', 'baseline')
        self.plan = self.base / 'plan.json'
        self.run = self.start_run('RG-SOC-01', self.plan, 'run')
        self.input = self.base / 'input.json'

    def start_run(self, cases, plan, name):
        with contextlib.redirect_stdout(io.StringIO()):
            qa.create_plan(plan_args(self.repo, plan, cases=cases))
            qa.init(NS(repo=self.repo, plan=plan, run_dir=self.base / name))
        run = self.base / name
        ctx = qa.read(run / 'context.json')
        ctx['runtime'] = {'verified': True, 'fingerprint': 'test-build', 'basis': 'isolated unit fixture'}
        qa.write(run / 'context.json', ctx)
        return run

    def git(self, *args):
        return subprocess.check_output(['git', '-C', str(self.repo), *args], stderr=subprocess.PIPE)

    def item(self, check='api', status='PASS', case='RG-SOC-01', **extra):
        # RG-SOC-01 depends on an external service, so a PASS must say which backend it ran on.
        if status == 'PASS' and case == 'RG-SOC-01':
            extra.setdefault('backend', 'real')
        ev = []
        for t in qa.EVIDENCE[check]:
            p = self.run / 'evidence' / f'{case}-{check}-{t}.txt'
            p.write_text('synthetic fixture for ledger unit test only')
            ev.append({'type': t, 'path': p.relative_to(self.run).as_posix()})
        return {'case_id': case, 'check_id': check, 'mode': check, 'result': status,
                'action': 'unit fixture action', 'observed': 'unit fixture observation', 'evidence': ev, **extra}

    def record(self, item):
        qa.write(self.input, item)
        with contextlib.redirect_stdout(io.StringIO()):
            qa.record(NS(run_dir=self.run, input=self.input))

    def report(self):
        with contextlib.redirect_stdout(io.StringIO()):
            code = qa.report(NS(run_dir=self.run, strict=True))
        return code, qa.read(self.run / 'results.json')

    def test_partial_is_not_complete_and_full_is(self):
        self.record(self.item())
        code, data = self.report()
        self.assertEqual(code, 2)
        self.assertEqual(data['counts'], {'PASS': 1, 'NOT_RUN': 1})
        self.assertEqual(data['backfill'][0]['result'], '部分')
        self.record(self.item('browser'))
        code, data = self.report()
        self.assertEqual(code, 0)
        self.assertEqual(data['completed_cases'], ['RG-SOC-01'])

    def test_missing_evidence_rejected(self):
        item = self.item(); item['evidence'] = []
        with self.assertRaises(ValueError): self.record(item)
        self.assertEqual(qa.entries(self.run), [])

    def test_api_cannot_replace_browser(self):
        item = self.item('browser'); item['mode'] = 'api'
        with self.assertRaises(ValueError): self.record(item)

    def test_retry_keeps_failure(self):
        self.record(self.item(status='FAIL'))
        self.record(self.item())
        self.record(self.item('browser'))
        code, data = self.report()
        self.assertTrue(data['checks'][0]['prior_failure'])
        self.assertEqual(len(qa.entries(self.run)), 3)
        self.assertEqual(code, 2)

    def test_product_change_blocks_record_and_completion(self):
        self.record(self.item())
        (self.repo / 'app.txt').write_text('changed')
        with self.assertRaises(ValueError): self.record(self.item())
        self.assertFalse(self.report()[1]['source_fresh'])

    def test_docs_writeback_keeps_results_fresh(self):
        self.record(self.item())
        (self.repo / qa.CHECKLIST).write_text('written back', encoding='utf-8')
        (self.repo / 'docs' / 'new.md').write_text('note')
        self.record(self.item('browser'))
        self.git('add', 'docs')
        self.git('commit', '-qm', 'docs only')
        self.assertTrue(self.report()[1]['source_fresh'])

    def test_skill_edit_keeps_results_fresh(self):
        before = qa.snapshot(self.repo)['fingerprint']
        (self.repo / '.claude').mkdir()
        (self.repo / '.claude' / 'x.md').write_text('skill edit')
        self.assertEqual(before, qa.snapshot(self.repo)['fingerprint'])

    def test_evidence_change_invalidates_result(self):
        item = self.item(); self.record(item)
        (self.run / item['evidence'][0]['path']).write_text('tampered')
        code, data = self.report()
        self.assertEqual(code, 1)
        self.assertEqual(data['checks'][0]['result'], 'ERROR')

    def test_plan_cannot_change_after_init(self):
        p = qa.read(self.run / 'plan.json'); p['cases'][0]['checks'].pop()
        qa.write(self.run / 'plan.json', p)
        with self.assertRaises(ValueError): self.report()

    def test_runtime_change_invalidates_old_pass(self):
        self.record(self.item())
        ctx = qa.read(self.run / 'context.json'); ctx['runtime']['fingerprint'] = 'other-build'
        qa.write(self.run / 'context.json', ctx)
        self.assertFalse(self.report()[1]['checks'][0]['fresh'])

    def test_outside_evidence_and_symlink_rejected(self):
        outside = self.base / 'outside.txt'; outside.write_text('outside')
        link = self.run / 'evidence' / 'link.txt'; link.symlink_to(outside)
        item = self.item(); item['evidence'][0]['path'] = 'evidence/link.txt'
        with self.assertRaises(ValueError): self.record(item)

    def test_blocked_requires_reason_and_kind(self):
        item = self.item(status='BLOCKED'); item['evidence'] = []
        with self.assertRaises(ValueError): self.record(item)
        item.update(reason='browser unsupported', blocker_kind='capability')
        self.record(item)
        self.assertEqual(self.report()[1]['counts']['BLOCKED'], 1)

    def test_run_directory_cannot_be_reused(self):
        with self.assertRaises(FileExistsError):
            qa.init(NS(repo=self.repo, plan=self.plan, run_dir=self.run))

    def test_unknown_files_are_visible_gaps(self):
        (self.repo / 'unmapped.txt').write_text('new')
        out = self.base / 'unknown-plan.json'
        with contextlib.redirect_stdout(io.StringIO()):
            qa.create_plan(plan_args(self.repo, out))
        plan = qa.read(out)
        self.assertIn('unmapped.txt', plan['unmapped_files'])
        self.assertTrue(plan['coverage_gaps'])
        self.assertEqual(list(plan['selected_suites']), ['S0-GATE'])

    def test_skill_and_docs_changes_are_not_unmapped(self):
        (self.repo / '.claude').mkdir()
        (self.repo / '.claude' / 'x.py').write_text('skill')
        (self.repo / 'docs' / 'x.txt').write_text('doc')
        out = self.base / 'non-product.json'
        with contextlib.redirect_stdout(io.StringIO()):
            qa.create_plan(plan_args(self.repo, out))
        self.assertEqual(qa.read(out)['unmapped_files'], [])

    def test_explicit_selection_has_no_diff_gap(self):
        (self.repo / 'unmapped.txt').write_text('new')
        out = self.base / 'explicit.json'
        with contextlib.redirect_stdout(io.StringIO()):
            qa.create_plan(plan_args(self.repo, out, cases='RG-AUTH-03'))
        self.assertEqual(qa.read(out)['coverage_gaps'], [])

    def test_index_change_affects_fingerprint(self):
        before = qa.snapshot(self.repo)['fingerprint']
        (self.repo / 'app.txt').write_text('staged')
        self.git('add', 'app.txt')
        (self.repo / 'app.txt').write_text('baseline')
        self.assertNotEqual(before, qa.snapshot(self.repo)['fingerprint'])

    def test_changed_policy_needs_impact_or_full(self):
        quiet, full = self.base / 'quiet.json', self.base / 'full.json'
        with contextlib.redirect_stdout(io.StringIO()):
            qa.create_plan(plan_args(self.repo, quiet, tier='3'))
            qa.create_plan(plan_args(self.repo, full, tier='3', full=True))
        self.assertEqual(list(qa.read(quiet)['selected_suites']), ['S-EDGE'])
        self.assertEqual(list(qa.read(full)['selected_suites']), ['S-EDGE', 'R-CHANGED'])

    def test_merged_case_resolves_to_primary_and_backfills(self):
        out = self.base / 'merged.json'
        with contextlib.redirect_stdout(io.StringIO()):
            qa.create_plan(plan_args(self.repo, out, cases='RG-H5-02'))
        plan = qa.read(out)
        self.assertEqual([c['id'] for c in plan['cases']], ['RG-SOC-03'])
        self.assertEqual(plan['cases'][0]['merged'][0]['id'], 'RG-H5-02')

    def test_stub_pass_requires_label_and_is_not_complete(self):
        self.run = self.start_run('RG-FILE-01', self.base / 'stub.json', 'stub-run')
        with self.assertRaises(ValueError): self.record(self.item(case='RG-FILE-01'))
        self.record(self.item(case='RG-FILE-01', backend='stub'))
        code, data = self.report()
        self.assertEqual(code, 2)
        self.assertEqual(data['completed_cases'], [])
        self.assertEqual(data['stub_passed_cases'], ['RG-FILE-01'])
        self.assertEqual(data['backfill'][0]['result'], 'PASS（替身）')

    def test_fault_injection_can_complete_on_stub(self):
        # No framework case is a fault-injection case yet, so mark one in the plan before init.
        plan = self.base / 'fault.json'
        with contextlib.redirect_stdout(io.StringIO()):
            qa.create_plan(plan_args(self.repo, plan, cases='RG-FILE-01'))
        data = qa.read(plan)
        for check in data['cases'][0]['checks']:
            check['fault_injection'] = True
        qa.write(plan, data)
        with contextlib.redirect_stdout(io.StringIO()):
            qa.init(NS(repo=self.repo, plan=plan, run_dir=self.base / 'fault-run'))
        self.run = self.base / 'fault-run'
        ctx = qa.read(self.run / 'context.json')
        ctx['runtime'] = {'verified': True, 'fingerprint': 'test-build', 'basis': 'isolated unit fixture'}
        qa.write(self.run / 'context.json', ctx)
        self.record(self.item(case='RG-FILE-01', backend='stub'))
        code, data = self.report()
        self.assertEqual(code, 0)
        self.assertEqual(data['completed_cases'], ['RG-FILE-01'])

    def test_real_backend_completes(self):
        self.run = self.start_run('RG-FILE-01', self.base / 'real.json', 'real-run')
        self.record(self.item(case='RG-FILE-01', backend='real'))
        self.assertEqual(self.report()[0], 0)

    def test_sensitive_file_fails_strict(self):
        self.record(self.item())
        self.record(self.item('browser'))
        (self.run / 'local.env').write_text('x')
        code, data = self.report()
        self.assertEqual(code, 2)
        self.assertEqual(data['sensitive_files'], ['local.env'])

    def test_manual_requires_confirmation(self):
        self.run = self.start_run('RG-SOC-03', self.base / 'manual.json', 'manual-run')
        item = self.item('manual', case='RG-SOC-03', backend='real')
        item['evidence'][0]['type'] = 'screenshot'
        with self.assertRaises(ValueError): self.record(item)

class ApiClientTests(unittest.TestCase):
    def setUp(self):
        seen = self.seen = {}
        class Handler(http.server.BaseHTTPRequestHandler):
            def log_message(self, *args):
                pass
            def do_GET(self):
                seen['headers'] = dict(self.headers)
                if self.path.startswith('/events'):
                    payload, ctype = b'data: one\n\nevent: x\ndata:two\n\n', 'text/event-stream'
                else:
                    code = 404 if self.path.startswith('/missing') else 200
                    payload, ctype = json.dumps({'code': code, 'msg': 'm'}).encode(), 'application/json'
                self.send_response(200)
                self.send_header('Content-Type', ctype)
                self.send_header('Content-Length', str(len(payload)))
                self.end_headers()
                self.wfile.write(payload)
        self.server = http.server.ThreadingHTTPServer(('127.0.0.1', 0), Handler)
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)
        self.api = sparkone_api.Api('tok', 'root', f'http://127.0.0.1:{self.server.server_port}')

    def test_http_200_with_business_404_is_not_success(self):
        response = self.api.get('/missing')
        self.assertEqual(response.status, 200)
        with self.assertRaises(AssertionError): sparkone_api.biz_ok(response)
        sparkone_api.biz_error(response, 404)

    def test_biz_error_rejects_success(self):
        with self.assertRaises(AssertionError): sparkone_api.biz_error(self.api.get('/ok'))

    def test_headers_and_summary_without_credentials(self):
        response = sparkone_api.biz_ok(self.api.get('/ok'))
        self.assertEqual(self.seen['headers']['Authorization'], 'Bearer tok')
        self.assertEqual(self.seen['headers']['X-Tenant-Code'], 'root')
        self.assertNotIn('tok', json.dumps(response.summary()))

    def test_stream_events_yields_each_data_frame(self):
        self.assertEqual(list(self.api.stream_events('/events')), ['one', 'two'])

    def test_unreachable_server_is_not_a_business_error(self):
        api = sparkone_api.Api(base_url='http://127.0.0.1:9')
        with self.assertRaises(AssertionError): sparkone_api.biz_error(api.get('/x', timeout=2))

if __name__ == '__main__':
    unittest.main()
