#!/usr/bin/env python3
"""Fail-closed source quality suite that does not require Android SDK or APK packaging."""
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
CHECKS = [
    [sys.executable, "ci/verify_repo_structure.py"],
    [sys.executable, "ci/verify_foundation.py"],
    [sys.executable, "ci/verify_universal_platform.py"],
    [sys.executable, "-m", "unittest", "discover", "-s", "tests",
     "-p", "test_engineering_baseline.py", "-v"],
    [sys.executable, "-m", "unittest", "discover", "-s", "tests",
     "-p", "test_diagnostics_contract.py", "-v"],
]
for command in CHECKS:
    print("POSTLAIN QUALITY:", " ".join(command), flush=True)
    subprocess.run(command, cwd=ROOT, check=True)
print("SOURCE QUALITY PASS; no APK/device claim", flush=True)
