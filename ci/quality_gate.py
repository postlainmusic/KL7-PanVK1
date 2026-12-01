#!/usr/bin/env python3
"""Fail-closed source quality suite that does not require Android SDK or APK packaging."""
from pathlib import Path
import subprocess
import sys
import os
import json
import time

ROOT = Path(__file__).resolve().parents[1]
CHECKS = [
    [sys.executable, "ci/verify_repo_structure.py"],
    [sys.executable, "ci/verify_foundation.py"],
    [sys.executable, "ci/verify_universal_platform.py"],
    [sys.executable, "-m", "unittest", "discover", "-s", "tests",
     "-p", "test_engineering_baseline.py", "-v"],
    [sys.executable, "-m", "unittest", "discover", "-s", "tests",
     "-p", "test_diagnostics_contract.py", "-v"],
    [sys.executable, "-m", "unittest", "discover", "-s", "tests",
     "-p", "test_module_recovery_policy.py", "-v"],
    [sys.executable, "-m", "unittest", "discover", "-s", "tests",
     "-p", "test_forge_planner.py", "-v"],
    [sys.executable, "-m", "unittest", "discover", "-s", "tests",
     "-p", "test_forge_evidence.py", "-v"],
]
results = []
for command in CHECKS:
    print("POSTLAIN QUALITY:", " ".join(command), flush=True)
    started = time.monotonic()
    try:
        process = subprocess.run(command, cwd=ROOT, check=False)
        code = process.returncode
    except OSError:
        code = 127
    results.append({"command": command[1:], "status": "PASS" if code == 0 else "FAIL",
                    "exit_code": code, "seconds": round(time.monotonic() - started, 3)})
    if code != 0:
        break
state = "PASS" if len(results) == len(CHECKS) and all(x["status"] == "PASS" for x in results) else "FAIL"
report = {"schema": 1, "source": "executed_ci_subprocesses", "commit": os.getenv("GITHUB_SHA", "local"),
          "source_checks": state, "device_test": "NOT_RUN", "apk_build": "NOT_RUN", "checks": results}
output = os.getenv("POSTLAIN_QUALITY_REPORT")
if output:
    target = Path(output)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
print("POSTLAIN SOURCE QUALITY:", state, "(APK and device acceptance separate)", flush=True)
if state != "PASS":
    raise SystemExit(1)
