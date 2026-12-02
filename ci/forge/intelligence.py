#!/usr/bin/env python3
"""Incremental, read-only POSTLAIN repo index. Git blob IDs are the cache keys."""
import argparse
import json
import os
from pathlib import Path
import re
import sqlite3
import subprocess
import sys
import hashlib
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
VERSION = '3'
SUFFIXES = {'.kt', '.kts', '.java', '.xml', '.py', '.yml', '.yaml', '.gradle'}
MAX_SOURCE = 1024 * 1024
SYMBOL = re.compile(r'\b(?:class|interface|object|typealias|fun|record|enum\s+class)\s+([A-Za-z_]\w*)')
IMPORT = re.compile(r'(?m)^\s*import\s+(?:static\s+)?([\w.*]+)')
RESOURCE = re.compile(r'@(?P<kind>drawable|mipmap|xml|style|layout|font|raw)/(?P<name>[\w]+)')
PACKAGE = re.compile(r'(?m)^\s*package\s+([\w.]+)')
LEGACY_JAVA = re.compile(r'''["']([A-Za-z_][A-Za-z0-9_]*)\.java["']''')


def ownership(name):
    if name.startswith(('kl7-gpu-system-app/', 'platform/', 'ci/', 'tools/', 'tests/',
                        'services/', 'cloudflare/', 'design-system/', '.github/')):
        return 'first_party'
    return 'vendor_or_other'


def files(root):
    p = subprocess.run(['git', '-C', str(root), 'ls-files', '--stage', '-z'], capture_output=True, check=False)
    if p.returncode == 0:
        dirty = subprocess.run(['git', '-C', str(root), 'diff', '--name-only', '-z', 'HEAD'], capture_output=True, check=False)
        changed = {os.fsdecode(v) for v in dirty.stdout.split(b'\x00') if v} if dirty.returncode == 0 else set()
        for item in p.stdout.split(b'\x00'):
            if not item or b'\t' not in item:
                continue
            mode_sha, raw = item.split(b'\t', 1)
            mode, sha, _stage = mode_sha.decode().split()
            name = os.fsdecode(raw)
            path = root / name
            if mode != '100644' and mode != '100755':
                continue  # Never dereference symlinks/submodules during scanning.
            if not path.is_file() or path.is_symlink():
                continue
            digest = sha if name not in changed else hashlib.sha256(path.read_bytes()).hexdigest()
            yield name, path, digest
    else:
        for path in sorted(root.rglob('*')):
            if (not path.is_file() or path.is_symlink() or '.git' in path.relative_to(root).parts
                    or path.suffix in ('.sqlite', '.sqlite3', '.db') or 'cache' in path.name and path.name.endswith(('-journal', '-wal', '-shm'))):
                continue
            yield path.relative_to(root).as_posix(), path, hashlib.sha256(path.read_bytes()).hexdigest()


def describe(name, path):
    owner = ownership(name)
    result = {'owner': owner, 'symbols': [], 'imports': [], 'references': [], 'resources': [], 'package': ''}
    if owner != 'first_party':
        return result
    if '/src/main/res/' in name and path.suffix.lower() not in SUFFIXES:
        folder = name.split('/src/main/res/', 1)[1].split('/', 1)[0].split('-', 1)[0]
        result['resources'].append([folder, path.stem.split('.', 1)[0]])
        return result
    if path.suffix.lower() not in SUFFIXES or path.stat().st_size > MAX_SOURCE:
        return result
    try:
        source = path.read_text(encoding='utf-8')
    except (UnicodeError, OSError):
        return result
    suffix = path.suffix.lower()
    if suffix in ('.java', '.kt', '.kts'):
        result['symbols'] = sorted(set(SYMBOL.findall(source)))[:250]
        result['imports'] = sorted(set(IMPORT.findall(source)))[:250]
        package = PACKAGE.search(source)
        result['package'] = package.group(1) if package else ''
    if suffix == '.xml':
        result['references'] = sorted(set((m.group('kind'), m.group('name')) for m in RESOURCE.finditer(source)))[:250]
        if '/src/main/res/' in name:
            folder = name.split('/src/main/res/', 1)[1].split('/', 1)[0].split('-', 1)[0]
            if folder == 'values':
                try:
                    document = ET.fromstring(source)
                    for el in document:
                        identifier = el.attrib.get('name')
                        kind = el.tag if el.tag != 'item' else el.attrib.get('type', '')
                        if identifier and re.fullmatch(r'[A-Za-z_]\w*', identifier):
                            result['resources'].append([kind, identifier])
                except ET.ParseError:
                    pass  # AAPT remains authoritative for malformed XML.
            else:
                result['resources'].append([folder, path.stem.split('.', 1)[0]])
    return result


def connect(db):
    db.parent.mkdir(parents=True, exist_ok=True)
    c = sqlite3.connect(db)
    c.execute('CREATE TABLE IF NOT EXISTS files (path TEXT PRIMARY KEY, digest TEXT NOT NULL, metadata TEXT NOT NULL)')
    c.execute('CREATE TABLE IF NOT EXISTS config (key TEXT PRIMARY KEY, value TEXT NOT NULL)')
    old = c.execute("SELECT value FROM config WHERE key='version'").fetchone()
    if old and old[0] != VERSION:
        c.execute('DELETE FROM files')
    c.execute("INSERT OR REPLACE INTO config VALUES('version',?)", (VERSION,))
    return c


def inspect(rows, root=None):
    definitions = set()
    for path, metadata in rows:
        if path.startswith('kl7-gpu-system-app/'):
            definitions.update(tuple(x) for x in metadata['resources'])
    findings = []
    for path, metadata in rows:
        if not path.endswith('/app/src/main/AndroidManifest.xml'):
            continue
        for kind, name in metadata['references']:
            if (kind, name) in definitions:
                continue
            priority = 'P0' if kind in ('drawable', 'mipmap') else 'P1'
            findings.append({'code': 'ANDROID_RESOURCE_MISSING', 'priority': priority,
                             'file': path, 'resource': kind + '/' + name,
                             'resolution': 'Restore the missing approved resource or correct the manifest reference; run AAPT'})
    if root:
        # Detect stale source-level tests before costly Android compilation.
        # This is evidence, not authorization to change test semantics automatically.
        android = {p for p, _ in rows if p.startswith('kl7-gpu-system-app/')}
        java_basenames = {Path(p).stem for p in android if p.endswith('.java')}
        kotlin_basenames = {Path(p).stem for p in android if p.endswith('.kt')}
        migrated = kotlin_basenames - java_basenames
        for path, _ in rows:
            if not path.startswith(('ci/', 'tools/')) or not path.endswith(('.py', '.mjs')):
                continue
            source_path = root / path
            if not source_path.is_file() or source_path.is_symlink() or source_path.stat().st_size > MAX_SOURCE:
                continue
            try:
                code = source_path.read_text(encoding='utf-8')
            except (OSError, UnicodeError):
                continue
            for name in sorted(set(LEGACY_JAVA.findall(code)) & migrated):
                findings.append({'code': 'KOTLIN_MIGRATION_GUARD_STALE', 'priority': 'P1',
                                 'file': path, 'resource': name + '.java',
                                 'resolution': 'Port guard to actual Kotlin API and rerun contracts; never blindly relax assertions'})
    return sorted(findings, key=lambda x: (x['priority'], x['file'], x['resource']))


def scan(root, db):
    conn = connect(db)
    old = dict(conn.execute('SELECT path,digest FROM files'))
    live = set()
    scanned, reused, first = 0, 0, 0
    touched = []
    for name, path, digest in files(root):
        live.add(name)
        if ownership(name) == 'first_party':
            first += 1
        if old.get(name) == digest:
            reused += 1
            continue
        metadata = describe(name, path)
        conn.execute('INSERT OR REPLACE INTO files VALUES(?,?,?)',
                     (name, digest, json.dumps(metadata, separators=(',', ':'))))
        scanned += 1
        touched.append(name)
    removed = sorted(set(old) - live)
    conn.executemany('DELETE FROM files WHERE path=?', ((name,) for name in removed))
    conn.commit()
    rows = [(p, json.loads(m)) for p, m in conn.execute('SELECT path,metadata FROM files')]
    conn.close()
    findings = inspect(rows, root)
    graph = None
    tool = root / 'tools' / 'repo_intelligence.py'
    if tool.is_file():
        try:
            import importlib.util
            spec = importlib.util.spec_from_file_location('forge_repo_graph', tool)
            graph_module = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(graph_module)
            graph = graph_module.analyze()
            impacted = graph_module.impacted_modules(graph['modules'], touched)
            graph = {'module_count': graph['module_count'], 'dependency_order': graph['dependency_order'],
                     'reverse_dependencies': graph['reverse_dependencies'], 'impacted_modules': impacted}
        except (ImportError, ValueError, OSError, KeyError) as exc:
            findings.append({'code': 'DEPENDENCY_GRAPH_INVALID', 'priority': 'P0',
                             'file': 'tools/repo_intelligence.py', 'resource': 'module_graph',
                             'resolution': 'Repair missing dependencies or dependency cycles and rerun graph verification'})
    return {'graph': graph, 'schema': 2, 'source': 'git_worktree_static_scan', 'total_files': len(live),
            'first_party_files': first, 'analyzed_or_updated': scanned, 'cache_reused': reused,
            'removed_count': len(removed), 'changed_sample': touched[:40],
            'findings': findings[:100], 'finding_count': len(findings),
            'apk_build': 'NOT_RUN', 'device_test': 'NOT_RUN'}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--repo', type=Path, default=ROOT)
    parser.add_argument('--cache', type=Path)
    parser.add_argument('--output', required=True, type=Path)
    parser.add_argument('--fail-on-p0', action='store_true')
    a = parser.parse_args()
    repo = a.repo.resolve()
    report = scan(repo, a.cache or repo / '.forge-cache' / 'knowledge.sqlite3')
    a.output.parent.mkdir(parents=True, exist_ok=True)
    a.output.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
    print('FORGE index:', report['total_files'], 'files,', report['analyzed_or_updated'],
          'updated,', report['cache_reused'], 'cache hits,', report['finding_count'], 'anomalies')
    for f in report['findings']:
        print(f'::warning file={f["file"]}::{f["code"]}: {f["resource"]}')
    return int(a.fail_on_p0 and any(f['priority'] == 'P0' for f in report['findings']))


if __name__ == '__main__':
    sys.exit(main())
