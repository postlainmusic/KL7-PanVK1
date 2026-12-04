#!/usr/bin/env python3
"""Offline PAMA source dependency guard; no heavyweight parser or imports."""
from __future__ import annotations
import argparse
import json
import re
import sys
from collections import defaultdict
from pathlib import Path

SOURCE_EXT = {'.c', '.cc', '.cpp', '.cxx', '.h', '.hh', '.hpp', '.hxx', '.ixx', '.m', '.mm', '.kt', '.java', '.swift'}
ROOTS = ('foundation', 'contracts', 'sdk', 'controllers', 'services', 'experience', 'modules', 'products', 'platforms', 'integrations', 'platform', 'framework')
ALLOW = {
    'foundation': {'foundation'},
    'contracts': {'foundation', 'contracts'},
    'sdk': {'foundation', 'contracts', 'sdk'},
    'controllers': {'foundation', 'contracts', 'sdk', 'controllers'},
    'services': {'foundation', 'contracts', 'sdk', 'services'},
    'experience': {'foundation', 'contracts', 'sdk', 'experience', 'platform'},
    'modules': {'foundation', 'contracts', 'sdk', 'services', 'experience', 'modules'},
    'products': {'foundation', 'contracts', 'sdk', 'controllers', 'services', 'experience', 'modules', 'products'},
    'integrations': {'foundation', 'contracts', 'sdk', 'services', 'integrations'},
    'platforms': set(ROOTS),
    'platform': {'foundation', 'contracts', 'sdk', 'controllers', 'platform'},
    'framework': {'foundation', 'contracts', 'sdk', 'controllers', 'platform', 'experience', 'framework'},
}
INCLUDE = re.compile(r'^\s*#\s*include\s*[<\"]([^>\"]+)[>\"]', re.MULTILINE)


def logical_component(relative: Path) -> str | None:
    parts = relative.parts
    if not parts or parts[0] not in ROOTS or len(parts) < 2:
        return None
    root = parts[0]
    if root == 'modules' and len(parts) > 3:
        return '/'.join(parts[:3])
    if root == 'products' and len(parts) > 2:
        return '/'.join(parts[:3])
    if root == 'platforms' and len(parts) > 2:
        return '/'.join(parts[:2])
    if root in ('services', 'experience') and parts[1] in ('data', 'rendering') and len(parts) > 3:
        return '/'.join(parts[:3])
    return '/'.join(parts[:2])


def scan(root: Path) -> dict:
    nodes: set[str] = set()
    edges: set[tuple[str, str]] = set()
    issues: list[dict[str, str]] = []
    scanned = 0
    for base in ROOTS:
        path = root / base
        if not path.is_dir():
            continue
        for f in sorted(path.rglob('*')):
            if not f.is_file() or f.suffix.lower() not in SOURCE_EXT:
                continue
            rel = f.relative_to(root)
            if set(rel.parts) & {'build', '.git', 'generated', 'tests', 'test'}:
                continue
            source = logical_component(rel)
            if source is None:
                continue
            nodes.add(source)
            scanned += 1
            try:
                body = f.read_text(encoding='utf-8')
            except (OSError, UnicodeError) as exc:
                issues.append({'kind': 'read_error', 'file': rel.as_posix(), 'detail': str(exc)})
                continue
            for target_str in INCLUDE.findall(body):
                include = Path(target_str)
                target = logical_component(include)
                if target is None:
                    continue
                nodes.add(target)
                edges.add((source, target))
                if target.split('/')[0] not in ALLOW[source.split('/')[0]]:
                    issues.append({'kind': 'layer_violation', 'file': rel.as_posix(), 'detail': f'{source} -> {target}'})
    adjacency: dict[str, set[str]] = defaultdict(set)
    for source, dest in edges:
        if source != dest:
            adjacency[source].add(dest)
    visited: set[str] = set()
    active: set[str] = set()
    stack: list[str] = []
    cycles: set[tuple[str, ...]] = set()
    def visit(node: str) -> None:
        visited.add(node)
        active.add(node)
        stack.append(node)
        for dest in sorted(adjacency[node]):
            if dest not in visited:
                visit(dest)
            elif dest in active:
                portion = stack[stack.index(dest):]
                rotations = [tuple(portion[i:] + portion[:i]) for i in range(len(portion))]
                cycles.add(min(rotations))
        stack.pop()
        active.remove(node)
    for node in sorted(nodes):
        if node not in visited:
            visit(node)
    for cycle in sorted(cycles):
        issues.append({'kind': 'dependency_cycle', 'file': '', 'detail': ' -> '.join([*cycle, cycle[0]])})
    return {'schema_version': 1, 'source_files_scanned': scanned, 'components': sorted(nodes), 'edges': [{'from': a, 'to': b} for a,b in sorted(edges)], 'issues': issues, 'limitations': ['Detects literal workspace-root-qualified #include only; compile commands and generated imports are not covered.', 'No JVM/Swift semantic import graph yet; augment with real build DAG once implemented.']}


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description='Check actual PAMA C/C++ include boundaries and cycles')
    parser.add_argument('--repo', type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument('--json', action='store_true')
    args = parser.parse_args(argv)
    if not args.repo.is_dir():
        parser.error('repository directory does not exist')
    result = scan(args.repo.resolve())
    if args.json:
        print(json.dumps(result, ensure_ascii=False, indent=2))
    else:
        print(f"PAMA dependency guard: {result['source_files_scanned']} source file(s), {len(result['edges'])} include edge(s), {len(result['issues'])} issue(s)")
        for issue in result['issues']:
            print(f"  {issue['kind']} {issue['file']}: {issue['detail']}")
        if not result['source_files_scanned']:
            print('NO SOURCE BASELINE: this is a guard smoke check, not proof of product dependencies.')
    return 1 if result['issues'] else 0


if __name__ == '__main__':
    sys.exit(main())
