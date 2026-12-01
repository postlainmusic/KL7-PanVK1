#!/usr/bin/env python3
"""Execute one CI command and record monotonic timing without logging its arguments."""
import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--stage", required=True)
    parser.add_argument("command", nargs=argparse.REMAINDER)
    options = parser.parse_args()
    if not re.fullmatch(r"[a-z][a-z0-9_]{0,63}", options.stage):
        parser.error("invalid stage")
    argv = options.command[1:] if options.command[:1] == ["--"] else options.command
    if not argv:
        parser.error("missing command")
    started = time.monotonic()
    try:
        result = subprocess.run(argv, check=False)
        exit_code = result.returncode
    except OSError as exc:
        print("FORGE step execution error:", type(exc).__name__, file=sys.stderr)
        exit_code = 127
    elapsed = round(time.monotonic() - started, 3)
    record = {
        "stage": options.stage, "seconds": elapsed, "exit_code": exit_code,
        "utc": datetime.now(timezone.utc).isoformat(),
    }
    destination = os.environ.get("POSTLAIN_FORGE_METRICS")
    if destination:
        target = Path(destination)
        target.parent.mkdir(parents=True, exist_ok=True)
        with target.open("a", encoding="utf-8") as stream:
            stream.write(json.dumps(record, sort_keys=True) + "\n")
    print("FORGE measured:", options.stage, elapsed, "seconds; exit:", exit_code, flush=True)
    return exit_code


if __name__ == "__main__":
    sys.exit(main())
