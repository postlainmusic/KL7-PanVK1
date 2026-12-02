#!/usr/bin/env python3
"""Bounded, fail-closed local CI repair for proven small migration/build mistakes.

Only allowlisted CI verifiers and the exact approved app icon may be repaired.
Any repaired build remains an ephemeral CI candidate and cannot publish OTA.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import sqlite3
import tempfile
import subprocess
import sys

from repair_intelligence import RepairMemory, plan, signature

ROOT = Path(__file__).resolve().parents[2]
GUARDS = {
    'lingua': 'ci/lingua_source_guard.py',
    'storage': 'ci/verify_postlain_storage.py',
    'logging': 'ci/verify_postlain_logging_contract.py',
    'runtime': 'ci/verify_game_runtime_contract.py',
    'architecture': 'ci/verify_console_architecture.py',
    'ui': 'ci/verify_ui_sync.py',
    'lingua_worker': 'ci/test_lingua_worker.mjs',
}
MAX_LOG = 96_000
MISSING = re.compile(r"FileNotFoundError: \[Errno 2\] No such file or directory: ['\"]([^'\"\n]{1,300}\.java)['\"]")
NODE_MISSING = re.compile(r"""Error: ENOENT: no such file or directory, open ['"]([^'"\n]{1,300}\.java)['"]""")
RESOURCE = re.compile(r'(?:AAPT:\s*)?error:\s*resource\s+drawable/postlain_master\s+.*not found', re.I)


def run(command, cwd, log_path=None, timeout=480):
    """Run fixed commands without shell, spool output to disk to bound memory use."""
    try:
        if log_path:
            log_path.parent.mkdir(parents=True, exist_ok=True)
        with open(log_path, 'w+b') if log_path else tempfile.TemporaryFile() as output:
            try:
                result = subprocess.run(command, cwd=cwd, stdout=output,
                                        stderr=subprocess.STDOUT, timeout=timeout, check=False)
                rc = result.returncode
            except (OSError, subprocess.TimeoutExpired) as error:
                rc = 124 if isinstance(error, subprocess.TimeoutExpired) else 127
                output.write(('\n' + type(error).__name__ + '\n').encode('ascii'))
            size = output.seek(0, 2)
            output.seek(max(0, size - MAX_LOG))
            log = output.read(MAX_LOG).decode('utf-8', errors='replace')
    except OSError:
        rc, log = 127, 'LocalLogUnavailable'
    failure = MISSING.search(log) or NODE_MISSING.search(log)
    if rc and failure:
        safe_name = re.sub(r'[^A-Za-z0-9_.-]', '', Path(failure.group(1)).name)[:80]
        print('::warning::FORGE_LEGACY_PATH: ' + safe_name)
    elif rc and 'AssertionError' in log:
        print('::warning::FORGE_CONTRACT_ASSERTION: needs targeted source review')
    elif rc and RESOURCE.search(log):
        print('::warning::FORGE_GENERATED_ICON_MISSING')
    elif rc:
        print('::warning::FORGE_UNCLASSIFIED_FAILURE: see sanitized resolution queue')
    print(f'FORGE AutoRepair command exit={rc}; raw output stays in runner')
    return rc, log

def stale_java_path_patch(root, verifier, log):
    """Replace one missing literal .java read path with an existing .kt source."""
    root, verifier = root.resolve(), verifier.resolve()
    allowed = {Path(v).name for v in GUARDS.values()}
    if verifier.parent != (root / 'ci').resolve() or verifier.name not in allowed:
        return None
    matches = MISSING.findall(log) + NODE_MISSING.findall(log)
    if len(set(matches)) != 1:
        return None
    missing = Path(matches[0])
    if missing.is_absolute() or '..' in missing.parts:
        return None
    old_target = (root / missing).resolve()
    if not old_target.is_relative_to(root) or old_target.exists():
        return None
    new_target = old_target.with_suffix('.kt')
    if not new_target.is_file() or new_target.is_symlink() or new_target.stat().st_size > 4_000_000:
        return None
    if not new_target.is_relative_to((root / 'kl7-gpu-system-app').resolve()):
        return None
    if verifier.is_symlink() or verifier.stat().st_size > 100_000:
        return None
    original = verifier.read_text(encoding='utf-8')
    old = missing.as_posix()
    if original.count(old) != 1:
        return None
    candidate = original.replace(old, missing.with_suffix('.kt').as_posix())
    if candidate == original:
        return None
    return original, candidate, 'STALE_JAVA_READ_PATH'


def approved_icon_patch(root, log):
    """Re-stage only the user-approved master icon when AAPT reports it missing."""
    if not RESOURCE.search(log):
        return None
    icon = (root / 'appicon/appicon.png').resolve()
    destination = (root / 'kl7-gpu-system-app/app/src/main/res/drawable-nodpi/postlain_master.png').resolve()
    if not icon.is_file() or icon.is_symlink() or not 0 < icon.stat().st_size < 10_000_000:
        return None
    if destination.is_symlink() or destination.exists() or not destination.is_relative_to(root.resolve()):
        return None
    return icon, destination, 'APPROVED_ICON_RESTAGE'


def report(state, rule, attempts, output, change=None):
    result = {'schema': 1, 'state': state, 'rule': rule,
              'attempts': attempts, 'autofix_committed': False,
              'release_eligible': state == 'PASS' and change is None, 'changed_path': change,
              'raw_logs_uploaded': False}
    if output:
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_text(json.dumps(result, indent=2) + '\n', encoding='utf-8')
    return result


def knowledge_path(root):
    explicit = os.environ.get('POSTLAIN_FORGE_REPAIR_MEMORY')
    if explicit:
        return Path(explicit)
    if os.environ.get('GITHUB_ACTIONS') == 'true':
        return Path.home() / '.cache/postlain-forge-repairs/repair.sqlite3'
    return root / '.forge-cache/repair.sqlite3'

def context_index():
    name = os.environ.get('POSTLAIN_FORGE_INDEX')
    if not name:
        return None
    candidate = Path(name)
    if not candidate.is_file() or candidate.stat().st_size > 2_000_000:
        return None
    try:
        content = json.loads(candidate.read_text(encoding='utf-8'))
        return content if isinstance(content, dict) else None
    except (OSError, ValueError):
        return None

def previous_failure(root, task, strategy, source, initial_log, exit_code):
    diagnosis = plan(initial_log, exit_code, task, context_index())
    key = signature(task, strategy, source, diagnosis)
    try:
        memory = RepairMemory(knowledge_path(root))
        previous = memory.previous(key)
        memory.close()
        return bool(previous and previous['outcome'] == 'ROLLED_BACK')
    except (OSError, sqlite3.DatabaseError):
        return False

def complete(root, task, source, initial_log, initial_code, state, rule, attempts,
             output, exit_code, change=None):
    result = report(state, rule, attempts, None, change)
    diagnosis = plan(initial_log, initial_code, task, context_index())
    diagnosis['automatic_patch_allowed'] = state == 'REPAIRED_EPHEMERAL'
    result['diagnosis'] = diagnosis
    key = signature(task, rule or 'NO_RULE', source, diagnosis)
    try:
        memory = RepairMemory(knowledge_path(root))
        previous = memory.previous(key)
        memory.record(key, rule or 'NO_RULE', state)
        memory.close()
        result['knowledge'] = {'state': 'STORED', 'previous': previous,
                               'signature': key}
    except (OSError, sqlite3.DatabaseError):
        result['knowledge'] = {'state': 'UNAVAILABLE'}
    if output:
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_text(json.dumps(result, indent=2) + '\n', encoding='utf-8')
    print('FORGE root:', diagnosis['root_code'], 'category:', diagnosis['category'],
          'impacted:', ','.join(diagnosis['affected_modules'][:12]) or 'not resolved')
    return result, exit_code

def flag_ephemeral_patch():
    environment = os.environ.get('GITHUB_ENV')
    if environment:
        with open(environment, 'a', encoding='utf-8') as stream:
            stream.write('FORGE_AUTOREPAIR_PATCHED=true\n')


def repair_guard(root, name, output=None):
    root = root.resolve()
    verifier = root / GUARDS[name]
    source = verifier.read_bytes() if verifier.is_file() else b''
    command = [sys.executable if verifier.suffix == '.py' else 'node', str(verifier)]
    if not verifier.is_file():
        return complete(root, name, source, '', 2, 'BLOCKED', None, 0, output, 2)
    rc, log = run(command, root)
    def end(state, rule, attempts, code, change=None):
        return complete(root, name, source, log, rc, state, rule, attempts,
                        output, code, change)
    if rc == 0:
        return end('PASS', None, 1, 0)
    proposal = stale_java_path_patch(root, verifier, log)
    if not proposal:
        return end('UNSUPPORTED', None, 1, rc)
    original, candidate, rule = proposal
    if previous_failure(root, name, rule, source, log, rc):
        return end('SKIPPED_KNOWN_FAILURE', rule, 1, rc)
    if verifier.suffix == '.py':
        try:
            compile(candidate, str(verifier), 'exec')
        except SyntaxError:
            return end('REJECTED_SYNTAX', rule, 1, rc)
    elif verifier.suffix == '.mjs':
        try:
            check = subprocess.run(['node', '--check', '--input-type=module'],
                                   input=candidate.encode('utf-8'),
                                   stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                                   timeout=15, check=False)
        except (OSError, subprocess.TimeoutExpired):
            return end('REJECTED_SYNTAX', rule, 1, rc)
        if check.returncode:
            return end('REJECTED_SYNTAX', rule, 1, rc)
    else:
        return end('REJECTED_SYNTAX', rule, 1, rc)
    try:
        verifier.write_text(candidate, encoding='utf-8')
        rc2, _ = run(command, root)
    except OSError:
        rc2 = 127
    if rc2 != 0:
        verifier.write_text(original, encoding='utf-8')
        return end('ROLLED_BACK', rule, 2, rc2)
    flag_ephemeral_patch()
    return end('REPAIRED_EPHEMERAL', rule, 2, 0,
               verifier.relative_to(root).as_posix())

def gradle_command(root):
    names = ('POSTLAIN_PREBUILT_CORE_JAR', 'POSTLAIN_FORGE_MAVEN_REPO',
             'POSTLAIN_FORGE_COORDINATES', 'APP_VERSION_CODE', 'APP_VERSION_NAME')
    for name in names:
        if not os.environ.get(name):
            raise ValueError('Missing required build parameter: ' + name)
    return [sys.executable, str(root / 'ci/forge/measure.py'), '--stage',
            'android_compile', '--', 'gradle', '--no-daemon', '--build-cache',
            '--parallel', '--configuration-cache', '--profile',
            *(f'-P{name}={os.environ[name]}' for name in names),
            ':app:assembleDebug', ':app:dependencies', '--configuration', 'debugRuntimeClasspath']


def repair_gradle(root, output=None, log_path=None):
    root = root.resolve()
    source = os.environ.get('GITHUB_SHA', 'local').encode('utf-8')
    try:
        command = gradle_command(root)
    except ValueError:
        return complete(root, 'gradle', source, '', 2, 'BLOCKED_CONFIG', None, 0, output, 2)
    log_path = log_path or root / '.forge-cache' / 'autorepair-gradle.log'
    rc, log = run(command, root / 'kl7-gpu-system-app', log_path, timeout=1800)
    def end(state, rule, attempts, code, change=None):
        return complete(root, 'gradle', source, log, rc, state, rule, attempts,
                        output, code, change)
    if rc == 0:
        return end('PASS', None, 1, 0)
    proposal = approved_icon_patch(root, log)
    if not proposal:
        return end('UNSUPPORTED', None, 1, rc)
    icon, destination, rule = proposal
    if previous_failure(root, 'gradle', rule, source, log, rc):
        return end('SKIPPED_KNOWN_FAILURE', rule, 1, rc)
    destination.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(icon, destination)
    if hashlib.sha256(icon.read_bytes()).digest() != hashlib.sha256(destination.read_bytes()).digest():
        destination.unlink(missing_ok=True)
        return end('REJECTED_INTEGRITY', rule, 1, rc)
    rc2, _ = run(command, root / 'kl7-gpu-system-app', log_path, timeout=1800)
    if rc2 != 0:
        destination.unlink(missing_ok=True)
        return end('ROLLED_BACK', rule, 2, rc2)
    flag_ephemeral_patch()
    return end('REPAIRED_EPHEMERAL', rule, 2, 0,
               destination.relative_to(root).as_posix())

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--task', required=True, choices=sorted([*GUARDS, 'gradle']))
    parser.add_argument('--output', type=Path)
    parser.add_argument('--log', type=Path)
    options = parser.parse_args()
    if options.task == 'gradle':
        result, rc = repair_gradle(ROOT, options.output, options.log)
    else:
        result, rc = repair_guard(ROOT, options.task, options.output)
    print('FORGE AutoRepair:', result['state'], 'attempts:', result['attempts'])
    return rc


if __name__ == '__main__':
    raise SystemExit(main())
