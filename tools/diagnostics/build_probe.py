#!/usr/bin/env python3
"""Measure a local command, never run arbitrary commands automatically."""
from __future__ import annotations
import argparse
import datetime as dt
import json
from pathlib import Path
import subprocess
import sys
import time


def execute(command: list[str], *, cwd: Path, label: str, out: Path | None) -> int:
    start = time.perf_counter_ns()
    wall_start = dt.datetime.now(dt.timezone.utc).isoformat()
    try:
        result = subprocess.run(command, cwd=cwd, check=False)
        code = result.returncode
    except OSError as exc:
        print(f'Unable to start command: {exc}', file=sys.stderr)
        code = 127
    duration_ms = (time.perf_counter_ns() - start) / 1_000_000
    record = {'schema_version': 1, 'label': label, 'started_at_utc': wall_start, 'duration_ms': round(duration_ms, 2), 'exit_code': code, 'outcome': 'success' if code == 0 else 'failure', 'cwd': str(cwd), 'command_argv': command}
    # JSON includes argv and cwd; keep local and never commit or auto-upload.
    if out:
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(record, indent=2) + '\n', encoding='utf-8')
    print(f"POSTLAIN build probe [{label}]: {duration_ms:.2f} ms, exit {code}")
    if out:
        print(f'Local report: {out}')
    return code


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description='Time local commands; no fake build claims')
    parser.add_argument('--label', required=True)
    parser.add_argument('--cwd', type=Path, default=Path.cwd())
    parser.add_argument('--out', type=Path, help='Local JSON report; do not commit private logs')
    parser.add_argument('command', nargs=argparse.REMAINDER, help='Command after --')
    args = parser.parse_args(argv)
    command = args.command
    if command and command[0] == '--':
        command = command[1:]
    if not command:
        parser.error('provide executable command after --')
    if not args.cwd.is_dir():
        parser.error('cwd does not exist')
    return execute(command, cwd=args.cwd.resolve(), label=args.label, out=args.out)


if __name__ == '__main__':
    sys.exit(main())
