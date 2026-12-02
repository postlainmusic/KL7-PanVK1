#!/usr/bin/env python3
"""FORGE compiler-log triage, correlated with the incremental repo index."""
import argparse
import json
from pathlib import Path
import re
import sys

MAX_LOG = 2_000_000
MAX_ISSUES = 100
ANSI = re.compile(r'\x1b\[[0-9;]*m')
CLOCK = re.compile(r'^\d{4}-\d\d-\d\dT\S+Z\s*')
PATTERNS = [
    ('AAPT_RESOURCE_MISSING', re.compile(r'(?:AAPT:\s*)?error:\s*resource\s+([\w/-]+)\s+.*not found', re.I), 'P0', 'Restore the expected resource or correct its reference; rerun AAPT'),
    ('KOTLIN_UNRESOLVED', re.compile(r'\be:\s*(\S+\.kt):(\d+):(\d+):\s*Unresolved reference:?\s*([^\r\n]*)'), 'P0', 'Check declaration, imports, package and owning module dependency'),
    ('KOTLIN_COMPILE', re.compile(r'\be:\s*(\S+\.kt):(\d+):(\d+):\s*([^\r\n]+)'), 'P1', 'Review compiler diagnostic and affected declarations'),
    ('JAVA_COMPILE', re.compile(r'(\S+\.java):(\d+):\s*error:\s*([^\r\n]+)'), 'P1', 'Review Java compiler diagnostic and module APIs'),
    ('PYTHON_MISSING_FILE', re.compile(r"""FileNotFoundError: \[Errno 2\] No such file or directory: ['"]([^'"\n]{1,300})['"]"""), 'P1', 'Check source migration and existing target'),
    ('NODE_MISSING_FILE', re.compile(r"""Error: ENOENT: no such file or directory, open ['"]([^'"\n]{1,300})['"]"""), 'P1', 'Check source migration and existing target'),
    ('NATIVE_COMPILE', re.compile(r'([^\s:]+\.(?:cpp|cc|c|h|hpp)):(\d+):\d+:\s*(?:fatal )?error:\s*([^\r\n]+)'), 'P1', 'Inspect native compiler error and referenced API'),
    ('PYTHON_ASSERTION', re.compile(r'\bAssertionError(?::\s*([^\r\n]*))?'), 'P1', 'Review source contract against implementation'),
    ('GRADLE_RESOLUTION', re.compile(r'(?:Could not resolve|Could not find)\s+([\w.:-]+)', re.I), 'P1', 'Inspect Gradle coordinates, repositories and dependency metadata'),
    ('GRADLE_TASK', re.compile(r"Execution failed for task '(:[^']+)'"), 'P2', 'Inspect the earliest preceding compiler or resource failure'),
]


def local_path(value):
    value = value.replace('\\', '/')
    for prefix in ('kl7-gpu-system-app/', 'platform/', 'ci/', 'tests/', 'tools/'):
        i = value.find(prefix)
        if i >= 0:
            part = value[i:]
            if len(part) < 240 and '..' not in Path(part).parts:
                return part
    return None


def clean_detail(value):
    # Restrict untrusted compiler messages to bounded, public-safe technical metadata.
    value = re.sub(r'(?i)\b(?:bearer|token|secret|password|apikey)\s*[=: ]+\S+', '[REDACTED]', value)
    value = re.sub(r'(?:/home/|/Users/|/tmp/|/storage/)\S+', '[PATH]', value)
    return re.sub(r'[^A-Za-z0-9_./: -]', '', value)[:96]


def diagnose(log, exit_code, index=None):
    seen, failures = set(), []
    for raw in log.splitlines():
        line = CLOCK.sub('', ANSI.sub('', raw)).strip()
        for code, rx, priority, resolution in PATTERNS:
            m = rx.search(line)
            if not m:
                continue
            groups = m.groups()
            where, line_number = None, None
            if code in ('KOTLIN_UNRESOLVED', 'KOTLIN_COMPILE', 'JAVA_COMPILE', 'NATIVE_COMPILE'):
                where = local_path(groups[0]); line_number = int(groups[1])
                detail = groups[-1]
            else:
                detail = groups[0] if groups and groups[0] is not None else code
            if code in ('PYTHON_MISSING_FILE', 'NODE_MISSING_FILE'):
                where = local_path(detail)
            if code == 'AAPT_RESOURCE_MISSING':
                source = re.search(r'([^\s:]+AndroidManifest\.xml):(\d+)', line)
                if source:
                    where = local_path(source.group(1)); line_number = int(source.group(2))
            detail = clean_detail(detail)
            key = (code, where, line_number, detail)
            if key not in seen:
                seen.add(key)
                failures.append({'code': code, 'priority': priority, 'file': where,
                                 'line': line_number, 'detail': detail, 'resolution': resolution,
                                 'source': 'compiler_log'})
            break
        if len(failures) >= MAX_ISSUES:
            break
    if index:
        for issue in index.get('findings', []):
            if issue.get('code') == 'ANDROID_RESOURCE_MISSING':
                if not any(f['code'] == 'AAPT_RESOURCE_MISSING' and issue['resource'] in f['detail'] for f in failures):
                    failures.append({'code': 'ANDROID_RESOURCE_MISSING', 'priority': issue['priority'],
                                     'file': issue['file'], 'line': None, 'detail': issue['resource'],
                                     'resolution': issue['resolution'], 'source': 'repository_index'})
            elif issue.get('code') == 'KOTLIN_MIGRATION_GUARD_STALE':
                failures.append({'code': 'KOTLIN_MIGRATION_GUARD_STALE',
                                 'priority': 'P1', 'file': issue['file'], 'line': None,
                                 'detail': issue['resource'],
                                 'resolution': 'Update source guard for Kotlin semantics',
                                 'source': 'repository_index'})
    ranking = {'P0': 0, 'P1': 1, 'P2': 2, 'P3': 3}
    failures.sort(key=lambda x: (ranking.get(x['priority'], 9),
                                 0 if x['source'] == 'compiler_log' else 1, x['code']))
    groups = {}
    for f in failures:
        key = (f['code'], f['detail'] if f['code'] in ('AAPT_RESOURCE_MISSING', 'ANDROID_RESOURCE_MISSING') else f['file'])
        if key not in groups:
            groups[key] = dict(f, occurrences=0)
        groups[key]['occurrences'] += 1
    problems = list(groups.values())[:MAX_ISSUES]
    state = 'PASS' if exit_code == 0 and not problems else ('FAIL' if exit_code else 'STATIC_WARNINGS')
    return {'schema': 1, 'source': 'compiler_and_repository_index', 'state': state,
            'compiler_exit_code': exit_code, 'root_cause': problems[0] if problems else None,
            'resolution_queue': problems, 'issue_count': len(problems),
            'autofix': 'NOT_APPLIED', 'apk_build': 'NOT_RUN', 'device_test': 'NOT_RUN'}


def main():
    p = argparse.ArgumentParser()
    p.add_argument('--log', type=Path, required=True)
    p.add_argument('--index', type=Path, required=True)
    p.add_argument('--output', type=Path, required=True)
    p.add_argument('--summary', type=Path)
    p.add_argument('--exit-code', type=int, required=True)
    a = p.parse_args()
    with a.log.open('rb') as stream:
        stream.seek(0, 2)
        stream.seek(max(0, stream.tell() - MAX_LOG))
        raw = stream.read(MAX_LOG)
    index = json.loads(a.index.read_text(encoding='utf-8'))
    report = diagnose(raw.decode('utf-8', errors='replace'), a.exit_code, index)
    a.output.parent.mkdir(parents=True, exist_ok=True)
    a.output.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
    lines = ['### FORGE Resolution Queue', '',
             f'Compiler: {a.exit_code} | Root cause: {report["root_cause"]["code"] if report["root_cause"] else "none"}', '']
    for i, item in enumerate(report['resolution_queue'][:12], 1):
        lines.append(f'{i}. **{item["priority"]} {item["code"]}**: {item["file"] or "unknown"} '
                     f'({item["detail"]}). {item["resolution"]}')
    if not report['resolution_queue'] and a.exit_code:
        lines.append('Compiler failed without a recognized signature; inspect the runner log.')
    if a.summary:
        with a.summary.open('a', encoding='utf-8') as output:
            output.write('\n'.join(lines) + '\n')
    print('FORGE diagnostics:', report['state'], '; grouped issues:', len(report['resolution_queue']))
    for item in report['resolution_queue'][:15]:
        print('::warning::' + item['priority'] + ' ' + item['code'] + ': ' + item['detail'])
    return 0


if __name__ == '__main__':
    sys.exit(main())
