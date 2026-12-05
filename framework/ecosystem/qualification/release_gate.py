#!/usr/bin/env python3
"""Fail-closed POSTLAIN Framework final release evidence gate.

This is SOURCE for a future execution, not an executed test or release.
Build, ABI, security, code-signing, platform and live integration evidence is
required after BOTH source groups. Never derives PASS from a source checklist.
"""
from __future__ import annotations
import argparse
import hashlib
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

REQUIRED = (
    "group1_source", "group2_source", "native_compile", "api_abi",
    "unit_tests", "integration_tests", "end_to_end", "dependencies",
    "memory_ownership", "concurrency", "lifecycle", "resource_management",
    "performance", "startup_shutdown", "idle_overhead", "cpu_gpu",
    "energy_thermal", "stress", "fault_recovery", "data_integrity",
    "regression", "security_privacy", "native_google_sign_in",
    "entitlement_signature", "phone_verification", "release_signature",
    "release_artifact", "android_device", "documentation",
)
SAFE_PATH = re.compile(r"^[A-Za-z0-9_./-]{1,300}$")
SHA = re.compile(r"^[a-f0-9]{64}$")
COMMIT = re.compile(r"^[0-9a-f]{40}$")


def file_evidence(repo: Path, entry: dict) -> str | None:
    path = entry.get("path")
    digest = entry.get("sha256")
    if (not isinstance(path, str) or not SAFE_PATH.fullmatch(path) or
            path.startswith("/") or ".." in Path(path).parts):
        return "invalid_evidence_path"
    if not isinstance(digest, str) or not SHA.fullmatch(digest):
        return "invalid_digest"
    candidate = (repo / path).resolve()
    if not candidate.is_relative_to(repo) or not candidate.is_file():
        return "missing_artifact"
    if candidate.stat().st_size <= 0:
        return "empty_artifact"
    h = hashlib.sha256()
    with candidate.open("rb") as stream:
        while True:
            chunk = stream.read(1024 * 1024)
            if not chunk:
                break
            h.update(chunk)
    return None if h.hexdigest() == digest else "artifact_digest_mismatch"


def real_android_signature(repo: Path, gate: dict) -> str | None:
    """Independently invoke Android SDK apksigner on the actual packaged APK."""
    artifact = gate.get("apk_path")
    if (not isinstance(artifact, str) or not SAFE_PATH.fullmatch(artifact) or
            artifact.startswith("/") or ".." in Path(artifact).parts):
        return "missing_signed_apk"
    path = (repo / artifact).resolve()
    if not path.is_relative_to(repo) or not path.is_file() or path.suffix != ".apk":
        return "missing_signed_apk"
    verifier = shutil.which("apksigner")
    if not verifier:
        return "apksigner_unavailable"
    try:
        completed = subprocess.run(
            [verifier, "verify", "--verbose", str(path)],
            capture_output=True, text=True, timeout=120, check=False)
    except (OSError, subprocess.TimeoutExpired):
        return "apksigner_execution_failed"
    return None if completed.returncode == 0 else "apk_signature_invalid"


def check(repo: Path, manifest: dict) -> dict:
    failures: dict[str, list[str]] = {}
    if manifest.get("schema") != 1:
        failures["manifest"] = ["unsupported_schema"]
    commit = manifest.get("commit")
    try:
        actual = subprocess.check_output(
            ["git", "-C", str(repo), "rev-parse", "HEAD"], text=True,
            stderr=subprocess.DEVNULL).strip()
    except (subprocess.CalledProcessError, FileNotFoundError):
        actual = None
    if (not isinstance(commit, str) or not COMMIT.fullmatch(commit) or
            actual != commit):
        failures.setdefault("manifest", []).append("missing_or_mismatched_head")
    sections = manifest.get("gates")
    if not isinstance(sections, list):
        sections = []
        failures.setdefault("manifest", []).append("gates_must_be_array")
    present: dict[str, dict] = {}
    for gate in sections:
        if not isinstance(gate, dict) or not isinstance(gate.get("id"), str):
            failures.setdefault("manifest", []).append("invalid_gate_entry")
            continue
        name = gate["id"]
        if name in present:
            failures.setdefault(name, []).append("duplicate_gate")
        else:
            present[name] = gate
    for name in REQUIRED:
        gate = present.get(name)
        issues: list[str] = []
        if not gate:
            issues.append("not_reported")
        else:
            if gate.get("status") != "PASS":
                issues.append("not_passed")
            evidence = gate.get("evidence")
            if not isinstance(evidence, list) or not evidence:
                issues.append("no_machine_evidence")
            else:
                for idx, item in enumerate(evidence):
                    if not isinstance(item, dict):
                        issues.append(f"evidence_{idx}_not_object")
                        continue
                    failure = file_evidence(repo, item)
                    if failure:
                        issues.append(f"evidence_{idx}_{failure}")
            if name in ("native_compile", "unit_tests", "integration_tests",
                        "end_to_end", "regression", "android_device"):
                if not isinstance(gate.get("run_id"), int) or gate["run_id"] <= 0:
                    issues.append("no_run_id")
                if gate.get("exit_code") != 0:
                    issues.append("no_successful_exit_code")
            if name in ("native_google_sign_in", "entitlement_signature",
                        "phone_verification"):
                if (not isinstance(gate.get("verified_backend"), bool) or
                        not gate["verified_backend"]):
                    issues.append("no_live_provider_proof")
            if name in ("release_signature", "release_artifact"):
                if (not isinstance(gate.get("signed_artifact"), bool) or
                        not gate["signed_artifact"]):
                    issues.append("unsigned_release")
                actual_signature = real_android_signature(repo, gate)
                if actual_signature:
                    issues.append(actual_signature)
        if issues:
            failures[name] = issues
    return {
        "schema": 1, "commit": commit, "verified_head": actual,
        "required_gates": len(REQUIRED),
        "passed_gates": len(REQUIRED) - len([k for k in failures if k in REQUIRED]),
        "accepted": not bool(failures), "failures": failures,
        "caution": "Evidence shape/digest checked locally; independently verify CI provenance and signature trust root."
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", default=".")
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--report", default="")
    args = parser.parse_args()
    repo = Path(args.repo).resolve()
    try:
        manifest = json.loads(Path(args.evidence).read_text(encoding="utf-8"))
        result = check(repo, manifest)
    except (OSError, ValueError, TypeError) as exc:
        result = {"accepted": False, "failures": {"manifest": [str(exc)]}}
    output = json.dumps(result, ensure_ascii=False, indent=2)
    print(output)
    if args.report:
        Path(args.report).write_text(output + "\n", encoding="utf-8")
    return 0 if result["accepted"] else 2


if __name__ == "__main__":
    sys.exit(main())
