#!/usr/bin/env python3
"""Sanitized repair planning and bounded outcome memory for FORGE CI."""
import hashlib
from pathlib import Path
import re
import sqlite3

KIND_RULES = {
    'PYTHON_MISSING_FILE': ('SOURCE_MIGRATION', 'P1', 'Inspect stale paths against the Kotlin/Java index'),
    'KOTLIN_MIGRATION_GUARD_STALE': ('SOURCE_MIGRATION', 'P1', 'Port old source assertions to Kotlin semantics'),
    'NODE_MISSING_FILE': ('SOURCE_MIGRATION', 'P1', 'Inspect stale paths against the Kotlin/Java index'),
    'AAPT_RESOURCE_MISSING': ('ANDROID_RESOURCE', 'P0', 'Verify approved asset provenance and rerun AAPT'),
    'ANDROID_RESOURCE_MISSING': ('ANDROID_RESOURCE', 'P0', 'Verify approved asset provenance and rerun AAPT'),
    'KOTLIN_UNRESOLVED': ('KOTLIN_API', 'P0', 'Inspect owner module, imports and transitive callers'),
    'KOTLIN_COMPILE': ('KOTLIN_API', 'P1', 'Inspect compiler-reported declarations'),
    'JAVA_COMPILE': ('JAVA_API', 'P1', 'Inspect compiler-reported declarations'),
    'NATIVE_COMPILE': ('NATIVE_API', 'P1', 'Inspect native header and ABI contracts'),
    'GRADLE_RESOLUTION': ('DEPENDENCY', 'P1', 'Verify declared dependencies and immutable artifacts'),
    'GRADLE_TASK': ('BUILD_TASK', 'P2', 'Inspect earliest compiler or resource error'),
    'PYTHON_ASSERTION': ('SOURCE_CONTRACT', 'P1', 'Review actual contract vs tested implementation'),
}
def sanitize(value):
    value = re.sub(r'(?i)\b(token|secret|password|api[_-]?key|authorization)\s*[=: ]+\S+', '[REDACTED]', str(value))
    value = re.sub(r'(?:/home/|/Users/|/storage/|/tmp/)\S+', '[PATH]', value)
    return re.sub(r'[^A-Za-z0-9_./: -]', '', value)[:120]
def plan(log, exit_code, task, index=None):
    from diagnostics import diagnose
    triage = diagnose(log[-2_000_000:], exit_code, index if exit_code else None)
    cause = triage['root_cause'] or {}
    code = cause.get('code', 'UNRECOGNIZED_FAILURE' if exit_code else 'PASS')
    kind, severity, action = KIND_RULES.get(code, ('UNCLASSIFIED', 'P1', 'Manual review of bounded CI evidence'))
    filename = cause.get('file')
    parts = filename.split('/') if isinstance(filename, str) else []
    module = parts[2] if len(parts) > 3 and parts[:2] == ['kl7-gpu-system-app', 'modules'] else None
    reverse = (index or {}).get('graph') or {}
    reverse = reverse.get('reverse_dependencies') or {}
    impacted = {module} if module else set()
    pending = [module] if module else []
    while pending and len(impacted) < 40:
        for next_module in reverse.get(pending.pop(), []):
            if next_module not in impacted:
                impacted.add(next_module)
                pending.append(next_module)
    return {'schema': 1, 'task': sanitize(task), 'category': kind,
            'root_code': code, 'priority': cause.get('priority', severity),
            'file': filename if isinstance(filename, str) and len(filename) < 240 else None,
            'affected_modules': sorted(impacted), 'related_issues': triage['issue_count'],
            'recommended_action': action, 'automatic_patch_allowed': False,
            'build_verified': False, 'device_verified': False}
def signature(task, strategy, input_bytes, diagnosis):
    digest = hashlib.sha256()
    for value in (task, strategy, diagnosis['root_code'], hashlib.sha256(input_bytes).hexdigest()):
        digest.update(str(value).encode('utf-8'))
        digest.update(b'\0')
    return digest.hexdigest()
class RepairMemory:
    """Only metadata and SHA-256 fingerprints. Never store source or raw logs."""
    def __init__(self, path):
        self.path = Path(path)
        self.path.parent.mkdir(parents=True, exist_ok=True)
        self.connection = sqlite3.connect(self.path, timeout=5)
        self.connection.execute('CREATE TABLE IF NOT EXISTS outcomes ('
                                'signature TEXT PRIMARY KEY, strategy TEXT NOT NULL, '
                                'outcome TEXT NOT NULL, observations INTEGER NOT NULL)')
        self.connection.commit()
    def previous(self, key):
        row = self.connection.execute('SELECT outcome,observations FROM outcomes WHERE signature=?', (key,)).fetchone()
        return {'outcome': row[0], 'observations': row[1]} if row else None
    def record(self, key, strategy, outcome):
        if not re.fullmatch(r'[0-9a-f]{64}', key):
            raise ValueError('Invalid repair fingerprint')
        if outcome not in ('PASS', 'UNSUPPORTED', 'REPAIRED_EPHEMERAL', 'ROLLED_BACK', 'REJECTED_SYNTAX',
                           'REJECTED_INTEGRITY', 'BLOCKED', 'BLOCKED_CONFIG', 'SKIPPED_KNOWN_FAILURE'):
            raise ValueError('Invalid repair outcome')
        self.connection.execute('INSERT INTO outcomes VALUES(?,?,?,1) '
                                'ON CONFLICT(signature) DO UPDATE SET '
                                'outcome=excluded.outcome,observations=outcomes.observations+1',
                                (key, strategy, outcome))
        self.connection.commit()
    def close(self):
        self.connection.close()
