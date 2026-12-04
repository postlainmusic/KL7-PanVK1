#!/usr/bin/env python3
"""POSTLAIN developer-only repository governance. Offline; standard library only.

Design constraints: deterministic source checks, fail-closed for confirmed errors,
explicit warnings for incomplete coverage, and no implicit writes or builds.
"""
from __future__ import annotations

import argparse
import importlib.util
import json
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path, PurePosixPath

OWNED_ROOTS = ('foundation', 'contracts', 'sdk', 'controllers', 'services',
               'experience', 'modules', 'products', 'platforms', 'integrations',
               'tools', 'tests', 'platform')
PUBLIC_ABIS = {
    'foundation/abi/postlain_foundation.h': ('PLF_ABI_MAJOR', 'PLF_ABI_MINOR'),
    'controllers/master/postlain_controller.h': ('PLC_ABI_MAJOR', 'PLC_ABI_MINOR'),
    'contracts/modules/postlain_module.h': ('PLM_CONTRACT_MAJOR', 'PLM_CONTRACT_MINOR'),
    'platform/abi/postlain_platform.h': ('PLP_ABI_MAJOR', 'PLP_ABI_MINOR'),
}
SOURCE_SUFFIX = {'.c', '.cc', '.cpp', '.cxx', '.h', '.hh', '.hpp', '.hxx', '.ixx', '.m', '.mm'}
START = '<!-- POSTLAIN-INVENTORY:START -->'
END = '<!-- POSTLAIN-INVENTORY:END -->'


def valid_path(name: str) -> str:
    if not name or '\\' in name or name.startswith('/') or '\0' in name:
        raise ValueError(f'Invalid repository-relative path: {name!r}')
    parts = PurePosixPath(name).parts
    if any(part in ('..', '.') for part in parts):
        raise ValueError(f'Unsafe path: {name!r}')
    return str(PurePosixPath(*parts))


def changed_from_git(root: Path, base: str) -> list[str]:
    # Git options are not accepted as a base ref. Arguments are never shell expanded.
    if not re.fullmatch(r'[A-Za-z0-9_./~-]{1,150}', base) or base.startswith('-'):
        raise ValueError('Invalid git base ref')
    run = subprocess.run(['git', '-C', str(root), 'diff', '--name-only', '-z', base, '--'],
                         capture_output=True, check=False)
    if run.returncode:
        raise ValueError('Git diff failed: ' + run.stderr.decode('utf-8', 'replace').strip()[:200])
    return [valid_path(p.decode('utf-8', 'replace')) for p in run.stdout.split(b'\0') if p]


def make_context(root: Path, changes: list[str]) -> dict:
    essential = ['docs/CHATGPT_CONTEXT_INDEX.md',
                 'docs/rules/AGENT_RULES.md', 'docs/rules/PROJECT_RULES.md']
    context = set(essential)
    impact = set()
    for path in changes:
        p = PurePosixPath(path)
        if p.parts:
            impact.add(p.parts[0])
        current = p.parent
        while str(current) not in ('', '.'):
            map_file = current / 'PHD.md'
            if (root / map_file).is_file():
                context.add(map_file.as_posix())
            # Local rules may be named SDK_CPP_RULES, not only CPP_RULES.
            if (root / current).is_dir():
                for rule in (root / current).glob('*_RULES.md'):
                    if rule.is_file():
                        context.add(rule.relative_to(root).as_posix())
            current = current.parent
        if path.endswith('.h') or path.endswith('.hpp'):
            context.add('docs/REPOSITORY_ARCHITECTURE.md')
        if path.startswith('docs/'):
            context.add('docs/MASTER_BLUEPRINT.md')
    if changes:
        context.add('PHD.md')
    return {'read_first': sorted(x for x in context if (root / x).is_file()),
            'changed_roots': sorted(impact),
            'note': 'Advisory navigation only; inspect actual dependent contracts before editing.'}


def abi_version(text: str, names: tuple[str, str]) -> tuple[int, int] | None:
    values = []
    for name in names:
        match = re.search(r'\b' + re.escape(name) + r'\s*=\s*(\d+)\b', text)
        if not match:
            return None
        values.append(int(match.group(1)))
    return tuple(values)  # type: ignore[return-value]


def strip_c_comments(text: str) -> str:
    # Conservative: literal content changes trigger review. Normalizes comments and whitespace.
    text = re.sub(r'/\*.*?\*/', '', text, flags=re.S)
    text = re.sub(r'//[^\n]*', '', text)
    return re.sub(r'\s+', '', text)


def inspect_abi(root: Path, changes: list[str], base: str | None) -> tuple[list[dict], list[str]]:
    issues = []
    notes = []
    relevant = sorted(set(changes) & set(PUBLIC_ABIS))
    if relevant and not base:
        notes.append('ABI comparison needs --base and local Git history; only version readability checked.')
    for path in relevant:
        current = root / path
        if not current.is_file():
            issues.append({'kind': 'abi_missing', 'path': path, 'detail': 'Public contract removed; explicit migration required.'})
            continue
        body = current.read_text(encoding='utf-8')
        version = abi_version(body, PUBLIC_ABIS[path])
        if version is None:
            issues.append({'kind': 'abi_version_missing', 'path': path, 'detail': 'Cannot read explicit major/minor constants.'})
            continue
        if not base:
            continue
        prior = subprocess.run(['git', '-C', str(root), 'show', f'{base}:{path}'],
                               capture_output=True, check=False)
        if prior.returncode:
            notes.append(f'ABI baseline unavailable for new contract {path}; review manually.')
            continue
        before = prior.stdout.decode('utf-8', 'replace')
        previous = abi_version(before, PUBLIC_ABIS[path])
        if previous is None:
            issues.append({'kind': 'abi_old_version_missing', 'path': path, 'detail': 'Baseline version could not be parsed.'})
        elif strip_c_comments(body) != strip_c_comments(before):
            if version <= previous:
                issues.append({'kind': 'abi_unversioned_change', 'path': path,
                               'detail': f'Contract changed without version increase: {previous} -> {version}. Review ABI/API, bump compatible minor or breaking major.'})
            else:
                notes.append(f'{path}: version bump {previous} -> {version} detected; ABI compatibility still needs compiler/consumer tests.')
        elif version < previous:
            issues.append({'kind': 'abi_version_regression', 'path': path, 'detail': f'{previous} -> {version}'})
    return issues, notes


def tracked_dirs(root: Path, changes: list[str], full: bool) -> list[Path]:
    selected = set()
    if full:
        for top in OWNED_ROOTS:
            base = root / top
            if base.is_dir():
                selected.update(p.parent for p in base.rglob('PHD.md'))
    else:
        for name in changes:
            p = (root / name).parent
            while p != root and root in p.parents:
                if (p / 'PHD.md').is_file():
                    selected.add(p)
                p = p.parent
    return sorted(selected)


def inventory_for(folder: Path) -> str:
    files = sorted(p.name for p in folder.iterdir() if p.is_file() and p.name != 'PHD.md'
                   and not p.name.startswith('.') and p.suffix not in {'.pyc', '.o', '.obj'})
    dirs = sorted(p.name + '/' for p in folder.iterdir() if p.is_dir() and
                  p.name not in {'__pycache__', 'build', 'out', 'generated', '.git'})
    out = [START, '<!-- Generated file/directory names only; descriptions above are human-authored. -->']
    out.extend(f'- `{name}`' for name in files + dirs)
    out.append(END)
    return '\n'.join(out)


def check_or_sync_maps(root: Path, changes: list[str], *, full: bool, sync: bool) -> tuple[list[dict], list[str], list[str]]:
    issues, notes, written = [], [], []
    for folder in tracked_dirs(root, changes, full):
        p = folder / 'PHD.md'
        body = p.read_text(encoding='utf-8')
        block = inventory_for(folder)
        path = p.relative_to(root).as_posix()
        has_start, has_end = START in body, END in body
        if has_start != has_end:
            issues.append({'kind': 'inventory_marker_error', 'path': path, 'detail': 'Unbalanced generated inventory markers.'})
            continue
        if not has_start:
            if sync:
                p.write_text(body.rstrip() + '\n\n' + block + '\n', encoding='utf-8')
                written.append(path)
            else:
                notes.append(f'{path}: no managed inventory; opt-in --sync-docs to enable drift checks.')
            continue
        actual = body.split(START, 1)[1].split(END, 1)[0]
        desired = block.split(START, 1)[1].split(END, 1)[0]
        if actual != desired:
            if sync:
                first, rest = body.split(START, 1)
                _, last = rest.split(END, 1)
                p.write_text(first + block + last, encoding='utf-8')
                written.append(path)
            else:
                issues.append({'kind': 'inventory_stale', 'path': path, 'detail': 'Files/child directories differ from managed PHD inventory.'})
    return issues, notes, written


def inspect_naming(root: Path, changes: list[str]) -> list[dict]:
    issues = []
    for name in changes:
        p = PurePosixPath(name)
        if not p.parts or p.parts[0] not in OWNED_ROOTS:
            continue
        path = root / name
        if not path.exists() or path.is_dir():
            continue
        if any(part.startswith(' ') or part.endswith(' ') for part in p.parts):
            issues.append({'kind': 'invalid_filename', 'path': name, 'detail': 'Leading/trailing spaces in path segment.'})
        if p.name.endswith('_RULES.md') and p.name not in {'AGENT_RULES.md', 'PROJECT_RULES.md'}:
            if len(p.parts) < 2:
                issues.append({'kind': 'misplaced_component_rules', 'path': name, 'detail': 'Component rules must live inside owning component.'})
        if p.suffix.lower() in SOURCE_SUFFIX and p.suffix != p.suffix.lower():
            issues.append({'kind': 'source_extension_case', 'path': name, 'detail': 'Use lower-case source extension.'})
    return issues


def check(root: Path, changes: list[str], *, base: str | None, full: bool, sync: bool) -> dict:
    started = time.perf_counter()
    issues, warnings = [], []
    try:
        spec = importlib.util.spec_from_file_location('postlain_dependency_guard',
                                                      Path(__file__).with_name('dependency_guard.py'))
        if spec is None or spec.loader is None:
            raise ImportError('Unable to import dependency_guard.py')
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        dep = module.scan(root)
        issues.extend({**item, 'path': item.get('file', '')} for item in dep['issues'])
        warnings.extend(dep['limitations'])
    except Exception as exc:
        dep = {'source_files_scanned': 0, 'edges': []}
        issues.append({'kind': 'dependency_guard_error', 'path': '', 'detail': str(exc)})
    abi_issues, abi_notes = inspect_abi(root, changes, base)
    issues += abi_issues
    warnings += abi_notes
    issues += inspect_naming(root, changes)
    doc_issues, doc_notes, written = check_or_sync_maps(root, changes, full=full, sync=sync)
    issues += doc_issues
    warnings += doc_notes
    if shutil.which('clang-format') is None:
        warnings.append('clang-format unavailable: formatter policy is configured but not executed.')
    warnings.append('ABI scan compares contract text/version, not compiled binary layout; build target DAG and per-module deliverable versions are not yet measurable.')
    warnings.append('No CI or APK build is started by this tool.')
    return {'schema_version': 1, 'status': 'fail' if issues else 'pass',
            'changed_files': changes, 'scope': 'all_maps' if full else 'changed_maps',
            'context': make_context(root, changes),
            'dependency': {'source_files_scanned': dep['source_files_scanned'],
                           'literal_edges': len(dep['edges'])},
            'issues': issues, 'warnings': warnings, 'documents_written': written,
            'duration_ms': round((time.perf_counter()-started)*1000, 2)}


def main(argv: list[str] | None = None) -> int:
    p = argparse.ArgumentParser(description='Offline POSTLAIN engineering governance guard')
    p.add_argument('--repo', type=Path, default=Path(__file__).resolve().parents[2])
    p.add_argument('--changed-file', action='append', default=[], metavar='PATH')
    p.add_argument('--base', help='Local git comparison ref; does not fetch network')
    p.add_argument('--all', action='store_true', help='Check every existing managed PHD map')
    p.add_argument('--sync-docs', action='store_true', help='Opt-in write of generated PHD inventory only')
    p.add_argument('--json', action='store_true')
    args = p.parse_args(argv)
    root = args.repo.resolve()
    if not root.is_dir():
        p.error('repository directory does not exist')
    try:
        changes = sorted(set(valid_path(x) for x in args.changed_file) |
                         set(changed_from_git(root, args.base) if args.base else []))
    except ValueError as exc:
        p.error(str(exc))
    result = check(root, changes, base=args.base, full=args.all, sync=args.sync_docs)
    if args.json:
        print(json.dumps(result, ensure_ascii=False, indent=2))
    else:
        print(f"POSTLAIN governance: {result['status'].upper()}, {len(result['issues'])} issue(s), "
              f"{len(result['changed_files'])} changed file(s), {result['duration_ms']} ms")
        for issue in result['issues']:
            print(f"  ERROR {issue['kind']} {issue.get('path','')}: {issue['detail']}")
        for note in result['warnings']:
            print(f'  NOTE {note}')
        if result['documents_written']:
            print('Updated PHD maps: ' + ', '.join(result['documents_written']))
        print('AI context: ' + ', '.join(result['context']['read_first']))
    return 1 if result['issues'] else 0


if __name__ == '__main__':
    sys.exit(main())
