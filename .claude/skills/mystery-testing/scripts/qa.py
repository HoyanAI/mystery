#!/usr/bin/env python3
"""Local QA ledger; never operates a browser or sends HTTP requests."""
import argparse
from collections import Counter
from contextlib import contextmanager
from datetime import datetime, timezone
import fnmatch
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys

if os.name == 'nt':
    import msvcrt
else:
    import fcntl

ASSETS = Path(__file__).resolve().parents[1] / 'assets'
CHECKLIST = 'docs/plans/next-reorg-regression-checklist.md'
STATUSES = {'PASS', 'FAIL', 'BLOCKED', 'ERROR', 'SKIPPED', 'NOT_RUN'}
EVIDENCE = {'api': ['api'], 'browser': ['dom', 'screenshot'], 'command': ['log'], 'manual': ['human_confirmation']}
MODES = set(EVIDENCE)
BLOCKERS = {'capability', 'environment', 'fixture', 'credential', 'approval'}
BACKENDS = {'real', 'stub'}
# Writing results back to these must not invalidate a run.
NON_PRODUCT = ('docs', '.claude')
SENSITIVE = ('.env', '*.env', '*.pem', '*.key', '*.p12', 'id_rsa*')

def now():
    return datetime.now(timezone.utc).isoformat()


@contextmanager
def locked_events(path):
    """Keep record appends serialized on both Windows and POSIX hosts."""
    with Path(path).open('a+', encoding='utf-8') as f:
        f.seek(0)
        if os.name == 'nt':
            msvcrt.locking(f.fileno(), msvcrt.LK_LOCK, 1)
        else:
            fcntl.flock(f, fcntl.LOCK_EX)
        try:
            yield f
        finally:
            f.seek(0)
            if os.name == 'nt':
                msvcrt.locking(f.fileno(), msvcrt.LK_UNLCK, 1)
            else:
                fcntl.flock(f, fcntl.LOCK_UN)

def read(path):
    return json.loads(Path(path).read_text(encoding='utf-8'))

def write(path, value, exclusive=False):
    with Path(path).open('x' if exclusive else 'w', encoding='utf-8') as f:
        json.dump(value, f, ensure_ascii=False, indent=2)
        f.write('\n')

def git(repo, *args):
    return subprocess.check_output(['git', '-C', str(repo), *args], stderr=subprocess.PIPE)

def is_product(name):
    return not any(name == d or name.startswith(d + '/') for d in NON_PRODUCT)

def snapshot(repo, base='HEAD'):
    repo = Path(git(repo, 'rev-parse', '--show-toplevel').decode().strip()).resolve()
    ref = git(repo, 'rev-parse', '--verify', base + '^{commit}').decode().strip()
    head = git(repo, 'rev-parse', 'HEAD').decode().strip()
    spec = ['--', '.'] + [f':(exclude){d}' for d in NON_PRODUCT]
    changed = set(git(repo, 'diff', '--name-only', '-z', ref, '--').decode().split('\0'))
    untracked = set(git(repo, 'ls-files', '--others', '--exclude-standard', '-z').decode().split('\0'))
    changed.update(untracked)
    changed.discard('')
    untracked.discard('')
    digest = hashlib.sha256()
    # Hash product content rather than commit ids, so docs-only commits stay fresh.
    tree = [l for l in git(repo, 'ls-tree', '-r', '-z', 'HEAD').decode().split('\0') if l]
    for line in sorted(l for l in tree if is_product(l.split('\t', 1)[1])):
        digest.update(line.encode() + b'\0')
    digest.update(git(repo, 'diff', '--cached', '--binary', 'HEAD', *spec))
    digest.update(git(repo, 'diff', '--binary', 'HEAD', *spec))
    for name in sorted(n for n in untracked if is_product(n)):
        path = repo / name
        if path.is_symlink():
            data = b'link:' + os.readlink(path).encode()
        else:
            data = path.read_bytes() if path.is_file() else b'directory-or-submodule'
        digest.update(name.encode() + b'\0' + hashlib.sha256(data).hexdigest().encode())
    return {'repo': str(repo), 'base_commit': ref, 'head': head, 'fingerprint': digest.hexdigest(),
            'changed_files': sorted(changed),
            'limitation': 'Git-visible product source only; docs/.claude, ignored files, dependencies and deployed runtime are excluded.'}

def parse_checklist(path):
    """Read active RG rows; the smoke subset repeats IDs in a shorter table and is skipped."""
    rows, feature = {}, ''
    for line in Path(path).read_text(encoding='utf-8').splitlines():
        if line.startswith('#'):
            feature = line.lstrip('# ').strip()
        cells = [c.strip() for c in line.strip().strip('|').split(' | ')]
        if len(cells) >= 8 and re.fullmatch(r'RG-[A-Z0-9]+-\d+', cells[0]) and cells[1] in {'P0', 'P1', 'P2'}:
            rows.setdefault(cells[0], {'priority': cells[1], 'feature': feature, 'preconditions': cells[3],
                                       'action': cells[4], 'expected': cells[5]})
    return rows

def load_coverage():
    return read(ASSETS / 'coverage.json')

def validate_coverage(coverage, rows):
    placed, problems = {}, []
    for suite in coverage['suites']:
        for entry in suite['cases']:
            if entry['id'] in placed:
                problems.append(f"{entry['id']} appears in {placed[entry['id']]} and {suite['id']}")
            placed[entry['id']] = suite['id']
            if not set(entry['layers']) <= MODES or not entry['layers']:
                problems.append(f"{entry['id']} has invalid layers")
    extras, merged = coverage['extras'], coverage['merged']
    for cid in rows:
        if cid not in placed and cid not in merged:
            problems.append(f'{cid} from the checklist is not classified')
    for cid in placed:
        if cid not in rows and cid not in extras:
            problems.append(f'{cid} is not in the checklist or extras')
        if cid in merged:
            problems.append(f'{cid} is both merged and executable')
    for cid, item in merged.items():
        if cid not in rows:
            problems.append(f'merged {cid} is not in the checklist')
        if item['into'] not in placed:
            problems.append(f"{cid} merges into non-executable {item['into']}")
    return problems

def validate_plan(plan):
    if plan.get('schema_version') != 2 or not isinstance(plan.get('cases'), list):
        raise ValueError('Unsupported plan schema')
    ids = set()
    for case in plan['cases']:
        cid = case['id']
        if not isinstance(cid, str) or not cid or cid in ids:
            raise ValueError('Duplicate or empty case ID')
        ids.add(cid)
        if not case.get('checks'):
            raise ValueError('Case needs at least one check')
        checks = set()
        for check in case['checks']:
            if not check.get('id') or check['id'] in checks:
                raise ValueError('Duplicate or empty check ID')
            checks.add(check['id'])
            if check.get('mode') not in MODES or not check.get('action') or not check.get('expected'):
                raise ValueError('Check needs mode, action and expected')
            if not check.get('evidence_types') or not isinstance(check['evidence_types'], list):
                raise ValueError('Check needs evidence_types')

def build_case(suite, entry, rows, coverage):
    source = rows.get(entry['id']) or coverage['extras'][entry['id']]
    merged = [{'id': cid, 'why': m['why']} for cid, m in coverage['merged'].items() if m['into'] == entry['id']]
    checks = [{'id': mode, 'mode': mode, 'action': source['action'], 'expected': source['expected'],
               'evidence_types': EVIDENCE[mode], 'required': True, 'deps': entry.get('deps', []),
               'fault_injection': entry.get('fault_injection', False)} for mode in entry['layers']]
    return {'id': entry['id'], 'suite': suite['id'], 'tier': suite['tier'], 'priority': source['priority'],
            'feature': source['feature'], 'preconditions': source['preconditions'], 'merged': merged, 'checks': checks}

def impacted(files):
    hits, unknown = {}, []
    rules = read(ASSETS / 'impact-rules.json')
    for path in files:
        matched = False
        for rule in rules:
            if any(fnmatch.fnmatchcase(path, p) for p in rule['patterns']):
                matched = True
                for sid in rule['suites']:
                    hits.setdefault(sid, []).append({'path': path, 'rule': rule['id']})
                if rule.get('stop'):
                    break
        if not matched:
            unknown.append(path)
    return hits, unknown

def select_suites(args, coverage, hits):
    """Return ({suite id: reason}, selection name); order comes from coverage.json."""
    suites = coverage['suites']
    if args.suites:
        wanted = set(args.suites.split(','))
        if not wanted <= {s['id'] for s in suites}:
            raise ValueError('Unknown suite ID')
        return {s['id']: '指定套件' for s in suites if s['id'] in wanted}, 'explicit-suites'
    if args.tier is not None:
        tiers = {int(t) for t in args.tier.split(',')}
        return {s['id']: '指定层级' for s in suites if s['tier'] in tiers and
                (s['policy'] == 'always' or args.full or s['id'] in hits)}, 'tier'
    chosen = {s['id']: '门禁每轮必跑' for s in suites if s['tier'] == 0}
    chosen.update({sid: '受变更影响' for sid in hits if sid not in chosen})
    return chosen, 'changed'

def create_plan(args):
    source = snapshot(args.repo, args.base)
    coverage = load_coverage()
    rows = parse_checklist(Path(source['repo']) / args.checklist)
    problems = validate_coverage(coverage, rows)
    if problems:
        raise ValueError('coverage.json is out of step with the checklist: ' + '; '.join(problems))
    hits, unknown = impacted([f for f in source['changed_files'] if is_product(f)])
    if args.cases:
        wanted = [coverage['merged'][c]['into'] if c in coverage['merged'] else c for c in args.cases.split(',')]
        known = {e['id'] for s in coverage['suites'] for e in s['cases']}
        if not set(wanted) <= known:
            raise ValueError('Unknown case ID')
        cases = [build_case(s, e, rows, coverage) for s in coverage['suites'] for e in s['cases'] if e['id'] in wanted]
        chosen, selection = {s['id']: '指定用例' for s in coverage['suites'] if any(e['id'] in wanted for e in s['cases'])}, 'explicit-cases'
    else:
        chosen, selection = select_suites(args, coverage, hits)
        cases = [build_case(s, e, rows, coverage) for s in coverage['suites'] if s['id'] in chosen for e in s['cases']]
    skipped = [{'suite': s['id'], 'tier': s['tier'], 'reason': '未受变更影响' if s['id'] not in hits else '不在所选范围'}
               for s in coverage['suites'] if s['id'] not in chosen]
    # Only change-driven selection claims to have covered the diff.
    gaps = [f'未映射文件需要人工判断影响：{p}' for p in unknown] if selection == 'changed' else []
    plan = {'schema_version': 2, 'created_at': now(), 'scope': args.scope, 'source': source, 'selection': selection,
            'selected_suites': chosen, 'not_selected': skipped, 'selection_reasons': hits, 'unmapped_files': unknown,
            'coverage_gaps': gaps, 'cases': cases}
    validate_plan(plan)
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    write(out, plan, exclusive=True)
    print(json.dumps({'plan': str(out.resolve()), 'suites': list(chosen), 'cases': len(cases),
                      'checks': sum(len(c['checks']) for c in cases), 'unmapped_files': len(unknown)}, ensure_ascii=False))

def coverage_stats(args):
    repo = Path(git(args.repo, 'rev-parse', '--show-toplevel').decode().strip())
    coverage = load_coverage()
    rows = parse_checklist(repo / args.checklist)
    problems = validate_coverage(coverage, rows)
    types = Counter()
    for line in (repo / args.checklist).read_text(encoding='utf-8').splitlines():
        cells = [c.strip() for c in line.strip().strip('|').split(' | ')]
        if len(cells) >= 8 and cells[0] in rows and cells[1] in {'P0', 'P1', 'P2'}:
            types[cells[2]] += 1
    entries = [(s, e) for s in coverage['suites'] for e in s['cases']]
    print(json.dumps({
        'checklist_cases': len(rows), 'checklist_checks': sum((2 if t == 'API+UI' else 1) * n for t, n in types.items()),
        'merged': len(coverage['merged']), 'extra_cases': len(coverage['extras']), 'executable_cases': len(entries),
        'executable_checks': sum(len(e['layers']) for _, e in entries),
        'by_tier': {f"T{t}": {'cases': sum(s['tier'] == t for s, _ in entries),
                              'checks': sum(len(e['layers']) for s, e in entries if s['tier'] == t)}
                    for t in sorted({s['tier'] for s in coverage['suites']})},
        'by_suite': {s['id']: len(s['cases']) for s in coverage['suites']},
        'problems': problems}, ensure_ascii=False, indent=2))
    return 2 if problems else 0

def init(args):
    plan = read(args.plan)
    validate_plan(plan)
    if not plan['cases']:
        raise ValueError('No selected cases; empty collection cannot be a passing run')
    current = snapshot(args.repo, plan['source']['base_commit'])
    if current['fingerprint'] != plan['source']['fingerprint'] or current['repo'] != plan['source']['repo']:
        raise ValueError('Source changed since plan; make a new plan')
    root = Path(args.run_dir).resolve()
    root.mkdir(parents=True, exist_ok=False, mode=0o700)
    (root / 'evidence').mkdir(mode=0o700)
    write(root / 'plan.json', plan)
    write(root / 'manifest.json', {'schema_version': 2, 'run_id': root.name, 'created_at': now(), 'source': current,
                                 'plan_sha256': hashlib.sha256((root / 'plan.json').read_bytes()).hexdigest()})
    write(root / 'context.json', {'runtime': {'verified': False, 'fingerprint': '', 'basis': ''},
                                 'capabilities': {}, 'fixtures': [], 'dependencies': {}, 'retained_data': [], 'notes': []})
    (root / 'events.jsonl').touch(mode=0o600)
    print(str(root))

def evidence(root, item):
    raw = item.get('path', '')
    if not raw or Path(raw).is_absolute():
        raise ValueError('Evidence path must be relative to run')
    p = (root / raw).resolve()
    if not p.is_relative_to((root / 'evidence').resolve()) or not p.is_file():
        raise ValueError('Evidence must be an existing file within run/evidence')
    if not item.get('type'):
        raise ValueError('Evidence requires type')
    return {'path': p.relative_to(root).as_posix(), 'type': item['type'],
            'sha256': hashlib.sha256(p.read_bytes()).hexdigest()}

def entries(root):
    return [json.loads(line) for line in (root / 'events.jsonl').read_text(encoding='utf-8').splitlines() if line.strip()]

def load_plan(root):
    manifest = read(root / 'manifest.json')
    if hashlib.sha256((root / 'plan.json').read_bytes()).hexdigest() != manifest['plan_sha256']:
        raise ValueError('Run plan changed; start a new run')
    plan = read(root / 'plan.json')
    validate_plan(plan)
    return plan

def record(args):
    root = Path(args.run_dir).resolve()
    plan, item = load_plan(root), read(args.input)
    validate_plan(plan)
    case = next((c for c in plan['cases'] if c['id'] == item.get('case_id')), None)
    check = next((c for c in case['checks'] if c['id'] == item.get('check_id')), None) if case else None
    if check is None or item.get('result') not in STATUSES:
        raise ValueError('Unknown check or result')
    if item.get('mode') != check['mode']:
        raise ValueError('Cannot replace UI obligation with API/manual result; create a separate check')
    if not isinstance(item.get('observed'), str) or not item['observed'].strip():
        raise ValueError('Observed outcome/reason required')
    status = item['result']
    if status in {'PASS', 'FAIL'} and not item.get('action'):
        raise ValueError('Actual action required')
    if status in {'BLOCKED', 'ERROR', 'SKIPPED', 'NOT_RUN'} and not item.get('reason'):
        raise ValueError('Reason required')
    if status == 'BLOCKED' and item.get('blocker_kind') not in BLOCKERS:
        raise ValueError('BLOCKED requires blocker_kind')
    ev = [evidence(root, e) for e in item.get('evidence', [])]
    if status in {'PASS', 'FAIL'} and not ev:
        raise ValueError('PASS/FAIL needs evidence')
    if status == 'PASS' and not set(check['evidence_types']).issubset({e['type'] for e in ev}):
        raise ValueError('PASS lacks required evidence types')
    if status == 'PASS' and check.get('deps') and item.get('backend') not in BACKENDS:
        raise ValueError('PASS on a check with external deps requires backend: real or stub')
    if item['mode'] == 'manual' and status == 'PASS' and not any(e['type'] == 'human_confirmation' for e in ev):
        raise ValueError('Manual PASS requires real human confirmation evidence')
    source = read(root / 'manifest.json')['source']
    current = snapshot(source['repo'], source['base_commit'])
    if current['fingerprint'] != source['fingerprint']:
        raise ValueError('Source changed during run; retain this run and start a new plan/run')
    context = read(root / 'context.json')
    event = {k: item[k] for k in ['case_id', 'check_id', 'mode', 'result', 'observed', 'action',
                                 'reason', 'blocker_kind', 'issue_id', 'backend'] if k in item}
    event.update(timestamp=now(), expected=check['expected'], evidence=ev,
                 runtime=context.get('runtime', {}),
                 context_sha256=hashlib.sha256((root / 'context.json').read_bytes()).hexdigest())
    # Serialize appends and attempt numbering; never overwrite old attempts.
    with locked_events(root / 'events.jsonl') as f:
        f.seek(0)
        prior = [json.loads(x) for x in f if x.strip()]
        event['attempt'] = 1 + sum(x['case_id'] == item['case_id'] and x['check_id'] == item['check_id'] for x in prior)
        f.write(json.dumps(event, ensure_ascii=False) + '\n')
        f.flush()
        os.fsync(f.fileno())
    print(json.dumps({'recorded': event['case_id'] + '/' + event['check_id'], 'attempt': event['attempt']}))

def cell(value):
    return str(value).replace('|', '\\|').replace('\n', ' ').replace('<', '&lt;').replace('>', '&gt;')

def sensitive_files(root):
    found = []
    for path in root.rglob('*'):
        if path.is_file() and any(fnmatch.fnmatchcase(path.name, p) for p in SENSITIVE):
            found.append(path.relative_to(root).as_posix())
    return sorted(found)

def case_status(checks):
    results = {r['result'] for r in checks}
    if results == {'PASS'}:
        return 'PASS（替身）' if any(r['stub_only'] for r in checks) else 'PASS'
    if 'FAIL' in results or 'ERROR' in results:
        return 'FAIL' if 'FAIL' in results else 'ERROR'
    if 'PASS' in results:
        return '部分'
    if 'BLOCKED' in results:
        return 'BLOCKED'
    return '未执行'

def report(args):
    root = Path(args.run_dir).resolve()
    plan, manifest, context = load_plan(root), read(root / 'manifest.json'), read(root / 'context.json')
    validate_plan(plan)
    events = entries(root)
    try:
        source_fresh = snapshot(manifest['source']['repo'], manifest['source']['base_commit'])['fingerprint'] == manifest['source']['fingerprint']
    except (subprocess.SubprocessError, OSError):
        source_fresh = False
    runtime = context.get('runtime', {})
    runtime_verified = bool(runtime.get('verified') is True and runtime.get('fingerprint') and runtime.get('basis'))
    rows = []
    for case in plan['cases']:
        for check in case['checks']:
            attempts = [e for e in events if (e['case_id'], e['check_id']) == (case['id'], check['id'])]
            last = attempts[-1] if attempts else {}
            valid_ev = True
            for ev in last.get('evidence', []):
                try:
                    valid_ev = valid_ev and evidence(root, ev)['sha256'] == ev['sha256']
                except (OSError, ValueError):
                    valid_ev = False
            prior_failure = any(e['result'] in {'FAIL', 'ERROR'} for e in attempts[:-1])
            run_runtime = last.get('runtime', {})
            fresh = source_fresh and runtime_verified and run_runtime == runtime
            result = last.get('result', 'NOT_RUN') if valid_ev else 'ERROR'
            stub = result == 'PASS' and last.get('backend') == 'stub'
            rows.append({'case_id': case['id'], 'check_id': check['id'], 'suite': case['suite'], 'tier': case['tier'],
                         'mode': check['mode'], 'required': check.get('required', True), 'result': result,
                         'observed': last.get('observed', '尚未执行'), 'reason': last.get('reason', ''),
                         'blocker_kind': last.get('blocker_kind', ''), 'issue_id': last.get('issue_id', ''),
                         'backend': last.get('backend', ''), 'stub_only': stub and not check.get('fault_injection'),
                         'attempts': len(attempts), 'prior_failure': prior_failure, 'fresh': fresh,
                         'evidence_valid': valid_ev, 'evidence': last.get('evidence', [])})
    completed, stub_passed, backfill = [], [], []
    for case in plan['cases']:
        checks = [r for r in rows if r['case_id'] == case['id'] and r['required']]
        if checks and all(r['result'] == 'PASS' and r['fresh'] and not r['prior_failure'] for r in checks):
            (stub_passed if any(r['stub_only'] for r in checks) else completed).append(case['id'])
        status = case_status(checks)
        issues = sorted({r['issue_id'] for r in checks if r['issue_id']})
        notes = [f"{r['check_id']}：{r['result']} {r['reason']}".strip() for r in checks if r['result'] != 'PASS']
        backfill.append({'id': case['id'], 'result': status, 'merged_from': '', 'note': '；'.join(issues + notes)})
        for item in case.get('merged', []):
            backfill.append({'id': item['id'], 'result': status, 'merged_from': case['id'], 'note': item['why']})
    sensitive = sensitive_files(root)
    gaps = plan.get('coverage_gaps', [])
    summary = {'run_id': manifest['run_id'], 'source_fresh': source_fresh, 'runtime_verified': runtime_verified,
               'counts': dict(Counter(r['result'] for r in rows)), 'total_checks': len(rows),
               'completed_cases': completed, 'stub_passed_cases': stub_passed, 'total_cases': len(plan['cases']),
               'coverage_gaps': gaps, 'not_selected': plan.get('not_selected', []),
               'sensitive_files': sensitive, 'checks': rows, 'backfill': backfill,
               'note': 'Counts describe observations. Completion also needs current source/runtime, no failed earlier attempt and a real backend; this is not automatic issue closure.'}
    write(root / 'results.json', summary)
    lines = [f"# 测试记录 {manifest['run_id']}", '', f"范围：{cell(plan.get('scope', ''))}",
             f"源码仍匹配：{source_fresh}；运行版本已登记核实：{runtime_verified}。",
             f"验证项：{len(rows)}；结果：{cell(summary['counts'])}；可关闭案例：{len(completed)}/{len(plan['cases'])}；仅替身通过：{len(stub_passed)}。",
             '历史失败后通过保留重试标记，不自动关闭；过期/未核实版本下的 PASS 只是观察结果；替身通过上线前要用真实服务再跑。', '']
    if sensitive:
        lines += ['> **警告：run 目录含敏感类型文件，请移出：** ' + cell('、'.join(sensitive)), '']
    for tier in sorted({r['tier'] for r in rows}):
        lines += [f'## T{tier}', '', '| 案例/检查点 | 模式 | 结果 | 有效版本 | 依赖 | 尝试 | 观察与证据 |', '| --- | --- | --- | --- | --- | --- | --- |']
        for r in (x for x in rows if x['tier'] == tier):
            links = ' '.join(f"[{cell(e['type'])}]({e['path']})" for e in r['evidence'])
            lines.append(f"| {cell(r['case_id'])}/{cell(r['check_id'])} | {r['mode']} | {r['result']} | {r['fresh']} | {cell(r['backend'])} | {r['attempts']}{'（曾失败）' if r['prior_failure'] else ''} | {cell(r['observed'])} {links} |")
        lines.append('')
    lines += ['## 阻塞与缺陷', '']
    for r in rows:
        if r['result'] in {'BLOCKED', 'ERROR', 'FAIL', 'SKIPPED'} or r['issue_id'] or r['prior_failure']:
            lines.append(f"- {cell(r['case_id'])}/{cell(r['check_id'])}：{r['result']}；{cell(r['blocker_kind'])} {cell(r['reason'])} {cell(r['issue_id'])}；证据有效={r['evidence_valid']}")
    lines += ['', '## 未选中的套件', '']
    lines.extend(f"- {cell(s['suite'])}（T{s['tier']}）：{cell(s['reason'])}" for s in plan.get('not_selected', []))
    lines += ['', '未选中不代表通过；上线前要跑全量。', '', '## 覆盖缺口与保留数据', '']
    lines.extend('- ' + cell(g) for g in gaps)
    lines.extend('- 保留数据：' + cell(x) for x in context.get('retained_data', []))
    lines += ['', '## 回填表', '', '写到回归清单的新一轮结果中，不覆盖历史。', '', '| 用例 | 结果 | 说明 |', '| --- | --- | --- |']
    for b in backfill:
        note = f"合并到 {b['merged_from']}：{b['note']}" if b['merged_from'] else b['note']
        lines.append(f"| {cell(b['id'])} | {b['result']} | {cell(note)} |")
    lines.append('')
    (root / 'report.md').write_text('\n'.join(lines), encoding='utf-8')
    print(json.dumps({'report': str(root / 'report.md'), 'counts': summary['counts'], 'completed_cases': len(completed),
                      'stub_passed_cases': len(stub_passed), 'sensitive_files': sensitive}, ensure_ascii=False))
    if args.strict:
        if any(r['result'] in {'FAIL', 'ERROR'} for r in rows):
            return 1
        if len(completed) != len(plan['cases']) or gaps or sensitive:
            return 2
    return 0

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest='command', required=True)
    p = sub.add_parser('plan', help='Write a test plan from the checklist and coverage map, not a test result')
    p.add_argument('--repo', default='.')
    p.add_argument('--base', default='HEAD', help='Exact commit/ref; merge-base must be resolved explicitly')
    p.add_argument('--tier', help='Comma-separated tiers, e.g. 0,1')
    p.add_argument('--full', action='store_true', help='With --tier, also include suites whose policy is changed')
    p.add_argument('--suites', help='Comma-separated suite IDs')
    p.add_argument('--cases', help='Comma-separated case IDs; merged IDs resolve to their primary case')
    p.add_argument('--checklist', default=CHECKLIST)
    p.add_argument('--scope', default='当前工作区变更')
    p.add_argument('--out', required=True)
    p.set_defaults(func=create_plan)
    p = sub.add_parser('coverage', help='Show dedupe statistics and validate the coverage map')
    p.add_argument('--repo', default='.')
    p.add_argument('--checklist', default=CHECKLIST)
    p.set_defaults(func=coverage_stats)
    p = sub.add_parser('init', help='Create a new run; refuses existing directories')
    p.add_argument('--repo', default='.')
    p.add_argument('--plan', required=True)
    p.add_argument('--run-dir', required=True)
    p.set_defaults(func=init)
    p = sub.add_parser('record', help='Validate and append one observed check result')
    p.add_argument('--run-dir', required=True)
    p.add_argument('--input', required=True)
    p.set_defaults(func=record)
    p = sub.add_parser('report', help='Rebuild status/report without executing any test')
    p.add_argument('--run-dir', required=True)
    p.add_argument('--strict', action='store_true', help='Exit 1 on failure/error, 2 on incomplete/stale/stub/gaps/sensitive files')
    p.set_defaults(func=report)
    args = parser.parse_args()
    try:
        return args.func(args) or 0
    except (ValueError, KeyError, TypeError, OSError, subprocess.SubprocessError) as exc:
        print(f'qa: {exc}', file=sys.stderr)
        return 2

if __name__ == '__main__':
    sys.exit(main())
