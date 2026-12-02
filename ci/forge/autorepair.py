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
import subprocess
import sys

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
NODE_MISSING = re.compile(r"Error: ENOENT: no such file or directory, open ['\\"]([^'\\"\\n]{1,300}\\.java)['\\"]")
RESOURCE = re.compile(r'(?:AAPT:\s*)?error:\s*resource\s+drawable/postlain_master\s+.*not found', re.I)


def run(command, cwd, log_path=None, timeout=480):
    """Run one fixed command without shell, keep raw logs runner-local."""
    try:
        result = subprocess.run(command, cwd=cwd, stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT, timeout=timeout, check=False)
        log = result.stdout[-MAX_LOG:].decode('utf-8', 'replace')
        rc = result.returncode
        raw = result.stdout
    except (OSError, subprocess.TimeoutExpired) as error:
        log, rc, raw = type(error).__name__, 124, type(error).__name__.encode()
    if log_path:
        log_path.parent.mkdir(parents=True, exist_ok=True)
        log_path.write_bytes(raw)
    failure = MISSING.search(log) or NODE_MISSING.search(log)
    if rc and failure:
        print('::warning::FORGE_LEGACY_PATH: ' + Path(failure.group(1)).name)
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
              'release_eligible': change is None, 'changed_path': change,
              'raw_logs_uploaded': False}
    if output:
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_text(json.dumps(result, indent=2) + '\n', encoding='utf-8')
    return result


def flag_ephemeral_patch():
    environment = os.environ.get('GITHUB_ENV')
    if environment:
        with open(environment, 'a', encoding='utf-8') as stream:
            stream.write('FORGE_AUTOREPAIR_PATCHED=true\n')


def repair_guard(root, name, output=None):
    root = root.resolve()
    verifier = root / GUARDS[name]
    if not verifier.is_file():
        return report('BLOCKED', None, 0, output), 2
    command = [sys.executable if verifier.suffix == '.py' else 'node', str(verifier)]
    rc, log = run(command, root)
    if rc == 0:
        return report('PASS', None, 1, output), 0
    proposal = stale_java_path_patch(root, verifier, log)
    if not proposal:
        return report('UNSUPPORTED', None, 1, output), rc
    original, candidate, rule = proposal
    try:
        compile(candidate, str(verifier), 'exec')
    except SyntaxError:
        return report('REJECTED_SYNTAX', rule, 1, output), rc
    verifier.write_text(candidate, encoding='utf-8')
    rc2, _ = run(command, root)
    if rc2 != 0:
        verifier.write_text(original, encoding='utf-8')
        return report('ROLLED_BACK', rule, 2, output), rc2
    flag_ephemeral_patch()
    return report('REPAIRED_EPHEMERAL', rule, 2, output,
                  verifier.relative_to(root).as_posix()), 0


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
    try:
        command = gradle_command(root)
    except ValueError:
        return report('BLOCKED_CONFIG', None, 0, output), 2
    log_path = log_path or root / '.forge-cache' / 'autorepair-gradle.log'
    rc, log = run(command, root / 'kl7-gpu-system-app', log_path, timeout=1800)
    if rc == 0:
        return report('PASS', None, 1, output), 0
    proposal = approved_icon_patch(root, log)
    if not proposal:
        return report('UNSUPPORTED', None, 1, output), rc
    icon, destination, rule = proposal
    destination.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(icon, destination)
    if hashlib.sha256(icon.read_bytes()).digest() != hashlib.sha256(destination.read_bytes()).digest():
        destination.unlink(missing_ok=True)
        return report('REJECTED_INTEGRITY', rule, 1, output), rc
    rc2, _ = run(command, root / 'kl7-gpu-system-app', log_path, timeout=1800)
    if rc2 != 0:
        destination.unlink(missing_ok=True)
        return report('ROLLED_BACK', rule, 2, output), rc2
    flag_ephemeral_patch()
    return report('REPAIRED_EPHEMERAL', rule, 2, output,
                  destination.relative_to(root).as_posix()), 0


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
