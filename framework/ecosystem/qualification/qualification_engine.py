#!/usr/bin/env python3
"""POSTLAIN Framework Qualification Engine: offline, fail-closed evidence auditor.

Coverage inventory != functional qualification. Sources prove presence, host
CTest proves only the scoped contract, and a KL7 JSON is an unauthenticated
device observation. No field in this tool can grant production ACCEPTED.
"""
from __future__ import annotations

import argparse
import hashlib
import importlib.util
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
MATRIX = "framework/ecosystem/qualification/criteria.json"
TRACKER = "docs/framework/MASTER_PROGRESS.md"
SHA256 = re.compile(r"[a-f0-9]{64}\Z")
COMMIT = re.compile(r"[a-f0-9]{40}\Z")
ID = re.compile(r"\d{2}\.\d+\Z")
GATES = frozenset(("source", "abi", "behavior", "integration", "device", "security", "external"))
TEST_PATHS = ("CMakeLists.txt", "framework/CMakeLists.txt",
              "framework/tests/abi_contract_test.cpp.in",
              "framework/tests/reference_contract_test.cpp")
DEVICE_PATHS = ("platform/tests/kl7/framework_diagnostic.cpp",
                "platform/tests/kl7/framework_diagnostic_extended.cpp",
                "platform/tests/kl7/framework_diagnostic_policy.cpp",
                "platform/tests/kl7/framework_coverage.hpp",
                "platform/tests/kl7/CMakeLists.txt",
                "platform/tests/kl7/build.gradle")
SOURCE_LINE = re.compile(r"^- \[[ x]\] (\d{2}\.\d+) (.+?) \| (IMPLEMENTED|PENDING|BLOCKED|VERIFIED|ACCEPTED)$", re.M)
DOMAIN_LINE = re.compile(r"^### (\d{2})\. (.+)$", re.M)


def secure_path(repo: Path, relative: object) -> Path | None:
    if not isinstance(relative, str) or not relative or len(relative) > 300:
        return None
    p = Path(relative)
    if p.is_absolute() or any(part in ("..", ".") for part in p.parts) or "\\" in relative:
        return None
    target = (repo / p).resolve()
    return target if target.is_relative_to(repo.resolve()) and target.is_file() else None


def sha_file(path: Path) -> str:
    hasher = hashlib.sha256()
    with path.open("rb") as stream:
        while block := stream.read(1024 * 1024):
            hasher.update(block)
    return hasher.hexdigest()


def source_scope(item: dict, gate: str) -> list[str]:
    scope = list(item["source_paths"])
    if gate != "source":
        scope += list(TEST_PATHS)
    if gate in ("device", "integration", "security", "external"):
        scope += list(DEVICE_PATHS)
    return sorted(set(scope))


def fingerprint(repo: Path, item: dict, gate: str) -> str | None:
    hasher = hashlib.sha256()
    for rel in source_scope(item, gate):
        path = secure_path(repo, rel)
        if path is None:
            return None
        hasher.update(rel.encode("utf-8") + b"\0")
        hasher.update(sha_file(path).encode("ascii") + b"\n")
    return hasher.hexdigest()


def check_manifest(repo: Path, manifest: object) -> list[str]:
    errors: list[str] = []
    if not isinstance(manifest, dict) or manifest.get("schema") != 1:
        return ["invalid_matrix_schema"]
    items = manifest.get("items")
    if not isinstance(items, list) or len(items) != 186:
        return ["matrix_must_contain_exactly_186_items"]
    tracker = secure_path(repo, TRACKER)
    cmake = secure_path(repo, "framework/CMakeLists.txt")
    if not tracker or not cmake:
        return ["missing_tracker_or_framework_cmake"]
    tracker_text = tracker.read_text(encoding="utf-8")
    expected = {m.group(1): (m.group(2), m.group(3)) for m in SOURCE_LINE.finditer(tracker_text)}
    domains = {int(m.group(1)): m.group(2) for m in DOMAIN_LINE.finditer(tracker_text)}
    cmake_text = cmake.read_text(encoding="utf-8")
    if len(expected) != 186 or len(domains) != 33:
        errors.append("tracker_drift_or_duplicate_ids")
    if len({x.get("id") for x in items if isinstance(x, dict)}) != 186:
        errors.append("duplicate_or_missing_item_id")
    for item in items:
        if not isinstance(item, dict):
            errors.append("non_object_item")
            continue
        id_ = item.get("id")
        if not isinstance(id_, str) or ID.fullmatch(id_) is None or id_ not in expected:
            errors.append("unknown_criterion:" + str(id_))
            continue
        number = int(id_.split(".")[0])
        title, source_status = expected[id_]
        if (item.get("domain") != number or item.get("domain_name") != domains.get(number)
                or item.get("title") != title or item.get("source_status") != source_status):
            errors.append("criterion_tracker_drift:" + id_)
        paths = item.get("source_paths")
        if not isinstance(paths, list) or len(paths) < 2 or len(set(map(str, paths))) != len(paths):
            errors.append("invalid_source_mapping:" + id_)
            continue
        for path in paths:
            if secure_path(repo, path) is None:
                errors.append("missing_or_unsafe_source:" + id_)
        owner = item.get("owner_api")
        test = item.get("abi_test")
        if (not isinstance(owner, str) or not isinstance(test, str)
                or test != "postlain_framework_" + owner + "_contract_test"
                or ("add_test(NAME " + test + " COMMAND " + test + ")") not in cmake_text):
            errors.append("missing_registered_abi_test:" + id_)
        gate_list = item.get("gates")
        if (not isinstance(gate_list, list) or "source" not in gate_list
                or "behavior" not in gate_list or "device" not in gate_list
                or set(gate_list) - GATES or len(gate_list) != len(set(gate_list))):
            errors.append("invalid_gate_plan:" + id_)
        tests = item.get("gate_tests")
        if (not isinstance(tests, dict) or set(tests) != GATES - {"source"}
                or tests.get("abi") != [test]):
            errors.append("invalid_gate_test_registry:" + id_)
        else:
            for gate_name, names in tests.items():
                if (not isinstance(names, list) or len(names) != len(set(names))
                        or any(not isinstance(name, str) or not name for name in names)):
                    errors.append("invalid_test_list:" + id_ + ":" + gate_name)
                if gate_name == "behavior":
                    for name in names:
                        if (not isinstance(name, str) or
                                name != "postlain_framework_criterion_" + id_ + "_behavior_test"
                                or not (
                                    re.search(r"add_test\(NAME\s+" + re.escape(name) + r"\s+COMMAND",
                                              cmake_text)
                                    or (
                                        "add_test(NAME postlain_framework_criterion_${criterion_id}_behavior_test"
                                        in cmake_text
                                        and "COMMAND postlain_framework_criterion_behavior_test"
                                        in cmake_text
                                        and re.search(
                                            r"foreach\(criterion_id\s+IN\s+ITEMS\s+([^)]*)\)",
                                            cmake_text) is not None
                                        and id_ in re.search(
                                            r"foreach\(criterion_id\s+IN\s+ITEMS\s+([^)]*)\)",
                                            cmake_text).group(1).split()
                                    )
                                )):
                            errors.append("missing_registered_behavior_test:" + id_)
        partial = item.get("diagnostic_probes")
        if (not isinstance(partial, list) or
                any(not isinstance(name, str) or not name for name in partial)):
            errors.append("invalid_partial_probe_list:" + id_)
    if set(expected) != {x.get("id") for x in items if isinstance(x, dict)}:
        errors.append("matrix_not_exact_tracker")
    return sorted(set(errors))


def current_head(repo: Path) -> str | None:
    try:
        value = subprocess.check_output(["git", "-C", str(repo), "rev-parse", "HEAD"],
                                        stderr=subprocess.DEVNULL, text=True).strip()
    except (OSError, subprocess.CalledProcessError):
        return None
    return value if COMMIT.fullmatch(value) else None


def unchanged_since(repo: Path, sha: str, paths: list[str],
                    component: str | None = None) -> bool:
    """Reuse proof only across ancestor commits with no affected source/dependency.

    The repository's conservative CI dependency planner is authoritative for
    indirect changes. Unknown planner/commit/changed paths invalidate proof.
    """
    head = current_head(repo)
    if not head or not isinstance(sha, str) or not COMMIT.fullmatch(sha):
        return False
    if sha == head:
        return True
    try:
        ancestry = subprocess.run(["git", "-C", str(repo), "merge-base", "--is-ancestor",
                                   sha, head], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        if ancestry.returncode != 0:
            return False
        changed = subprocess.check_output(
            ["git", "-C", str(repo), "diff", "--name-only", "-z", sha, head],
            stderr=subprocess.DEVNULL).decode("utf-8").split("\0")
        changed = [p for p in changed if p]
        if set(paths).intersection(changed):
            return False
        if component is not None:
            planner = repo / "tools/automation/ci_plan.py"
            if not planner.is_file():
                return False
            spec = importlib.util.spec_from_file_location("postlain_qualification_planner", planner)
            if spec is None or spec.loader is None:
                return False
            module = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(module)
            impacted = set(module.plan_files(changed)["components"])
            if component == "all":
                return not impacted
            if "fw_" + component in impacted:
                return False
        return True
    except (OSError, UnicodeError, subprocess.CalledProcessError, ImportError, ValueError):
        return False


def ctest_results(path: Path | None) -> dict[str, str]:
    if path is None:
        return {}
    root = ET.parse(path).getroot()
    tests: dict[str, str] = {}
    for case in root.iter("testcase"):
        name = case.get("name", "")
        if not name or name in tests:
            raise ValueError("missing_or_duplicate_ctest_name")
        outcome = "FAIL" if any(case.find(k) is not None for k in ("failure", "error")) else (
            "NOT_MEASURED" if case.find("skipped") is not None else "PASS")
        tests[name] = outcome
    if not tests:
        raise ValueError("empty_ctest_report")
    return tests


def device_results(repo: Path, path: Path | None, items: list[dict]) -> dict:
    if path is None:
        return {"status": "NOT_MEASURED", "reason": "device_report_not_provided"}
    data = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(data, dict):
        return {"status": "FAIL", "reason": "device_report_is_not_object"}
    sha = data.get("source_sha")
    if not isinstance(sha, str) or not COMMIT.fullmatch(sha):
        return {"status": "FAIL", "reason": "invalid_source_commit"}
    # Device provenance is scoped to all Framework source and diagnostic files.
    paths = sorted({p for item in items for p in source_scope(item, "device")})
    if not unchanged_since(repo, sha, paths, component="all"):
        return {"status": "STALE", "reason": "not_ancestor_or_device_source_changed", "source_sha": sha}
    extended = data.get("extended", {})
    if not isinstance(extended, dict):
        return {"status": "FAIL", "reason": "malformed_extended"}
    abi = extended.get("api_probes", [])
    policy = extended.get("policy_tests", {}).get("cases", [])
    original = data.get("cases", [])
    behaviour = extended.get("behaviour", [])
    soak = extended.get("bounded_lifecycle_soak", {})
    if not all(isinstance(value, list) for value in (abi, policy, original, behaviour)):
        return {"status": "FAIL", "reason": "malformed_test_cases"}
    all_tests = abi + policy + original + behaviour + ([soak] if isinstance(soak, dict) else [])
    counts = Counter(x.get("status") for x in all_tests if isinstance(x, dict))
    observed = {x.get("name"): x.get("status") for x in all_tests
                if isinstance(x, dict) and isinstance(x.get("name"), str)}
    scoped = {}
    for item in items:
        labels = item.get("diagnostic_probes", [])
        if not labels:
            continue
        results = [observed.get(name) for name in labels]
        scoped[item["id"]] = ("PARTIAL_PASS" if all(value == "PASS" for value in results)
                              else "PARTIAL_FAIL" if "FAIL" in results
                              else "NOT_MEASURED")
    return {"status": "OBSERVED_UNATTESTED", "source_sha": sha,
            "recorded_pass": counts["PASS"] + counts["ABI_PASS"],
            "recorded_fail": counts["FAIL"] + counts["ABI_FAIL"],
            "recorded_blocked": counts["BLOCKED"],
            "scoped_diagnostic_probes": scoped,
            "note": "User-exported device JSON has no cryptographic attestation and is NOT criterion acceptance."}


def verify_record(repo: Path, item: dict, gate: str, record: dict) -> tuple[str, str]:
    if record.get("status") not in ("PASS", "FAIL", "BLOCKED"):
        return "FAIL", "invalid_record_status"
    if record["status"] != "PASS":
        return record["status"], "external_reported_" + record["status"].lower()
    test_id = record.get("test_id")
    expected_tests = item["gate_tests"].get(gate, [])
    if not expected_tests or test_id not in expected_tests:
        return "FAIL", "unregistered_criterion_test"
    artifact = record.get("artifact")
    if not isinstance(artifact, dict):
        return "FAIL", "missing_machine_evidence"
    path = secure_path(repo, artifact.get("path"))
    if (path is None or not isinstance(artifact.get("sha256"), str)
            or not SHA256.fullmatch(artifact["sha256"])
            or sha_file(path) != artifact["sha256"]):
        return "FAIL", "missing_or_invalid_artifact_digest"
    current = fingerprint(repo, item, gate)
    if current is None:
        return "FAIL", "missing_source_dependency"
    if record.get("fingerprint") != current:
        return "STALE", "source_or_dependency_changed"
    source_sha = record.get("source_sha")
    if not unchanged_since(repo, source_sha, source_scope(item, gate), component=item["owner_api"]):
        return "STALE", "source_commit_not_compatible"
    if not isinstance(record.get("run_id"), (str, int)) or not str(record["run_id"]).strip():
        return "FAIL", "missing_execution_run_id"
    # Authenticity of CI/provider records is not verified via this offline format.
    return "PASS_RECORDED", "file_hash_and_source_compatible_not_independently_attested"


def evaluate(repo: Path, manifest: dict, records: list[dict],
             host: dict[str, str], device: dict) -> dict:
    errors: list[str] = []
    by_id: dict[tuple[str, str], dict] = {}
    ids = {x["id"] for x in manifest["items"]}
    for record in records:
        if not isinstance(record, dict):
            errors.append("invalid_evidence_entry")
            continue
        key = (record.get("criterion_id"), record.get("gate"))
        if key[0] not in ids or key[1] not in GATES or key in by_id:
            errors.append("invalid_or_duplicate_evidence:" + str(key))
            continue
        by_id[key] = record
    results = []
    total = Counter()
    for item in manifest["items"]:
        gates = {}
        for gate in item["gates"]:
            if gate == "source":
                gates[gate] = "SOURCE_PRESENT" if all(
                    secure_path(repo, p) is not None for p in item["source_paths"]) else "FAIL"
            elif (item["id"], gate) in by_id:
                outcome, reason = verify_record(repo, item, gate, by_id[(item["id"], gate)])
                gates[gate] = outcome
                if outcome in ("FAIL", "STALE"):
                    errors.append(item["id"] + ":" + gate + ":" + reason)
            elif gate == "abi" and item["abi_test"] in host:
                gates[gate] = "HOST_CONTRACT_" + host[item["abi_test"]]
            elif gate == "behavior" and item["gate_tests"]["behavior"]:
                expected = item["gate_tests"]["behavior"]
                outcomes = [host.get(name) for name in expected]
                if all(outcome == "PASS" for outcome in outcomes):
                    gates[gate] = "HOST_BEHAVIOR_PASS"
                elif "FAIL" in outcomes:
                    gates[gate] = "HOST_BEHAVIOR_FAIL"
                else:
                    gates[gate] = "NOT_MEASURED"
            else:
                gates[gate] = "NOT_MEASURED"
        # Never promote source existence / ABI contract success into feature acceptance.
        summary = "FAIL" if "FAIL" in gates.values() or "HOST_CONTRACT_FAIL" in gates.values() or "HOST_BEHAVIOR_FAIL" in gates.values() else (
            "BLOCKED" if "BLOCKED" in gates.values() else "NOT_MEASURED")
        if all(x in ("SOURCE_PRESENT", "PASS_RECORDED") for x in gates.values()):
            summary = "REVIEW_REQUIRED"  # no unilateral acceptance
        total[summary] += 1
        results.append({"id": item["id"], "title": item["title"], "domain": item["domain"],
                        "source_status": item["source_status"], "gates": gates,
                        "fingerprints": {gate: fingerprint(repo, item, gate)
                                         for gate in item["gates"] if gate != "source"},
                        "diagnostic_probe": device.get("scoped_diagnostic_probes", {}).get(
                            item["id"], "NOT_MEASURED"),
                        "status": summary, "accepted": False})
    mapped_tests = {item["abi_test"] for item in manifest["items"]}
    return {"schema": 1, "engine": "postlain.framework.qualification.v1",
            "engine_status": "FAIL" if errors else "PASS",
            "release_accepted": False, "items": results,
            "summary": {"criteria": len(results), "accepted": 0, "status_counts": dict(total),
                        "framework_abi_tests_mapped": len(mapped_tests),
                        "framework_host_contract_pass": sum(host.get(name) == "PASS" for name in mapped_tests),
                        "framework_host_contract_fail": sum(host.get(name) == "FAIL" for name in mapped_tests),
                        "host_behavior_pass": sum(host.get(test) == "PASS"
                                                  for item in manifest["items"]
                                                  for test in item["gate_tests"]["behavior"]),
                        "host_behavior_fail": sum(host.get(test) == "FAIL"
                                                  for item in manifest["items"]
                                                  for test in item["gate_tests"]["behavior"]),
                        "total_host_tests_observed": len(host), "device": device,
                        "note": "No criterion is ACCEPTED without independent approval and full real evidence."},
            "errors": errors}


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", type=Path, default=ROOT)
    parser.add_argument("--manifest", type=Path, default=None)
    parser.add_argument("--ctest-junit", type=Path)
    parser.add_argument("--device-report", type=Path)
    parser.add_argument("--evidence", type=Path)
    parser.add_argument("--report", type=Path)
    parser.add_argument("--strict-acceptance", action="store_true")
    args = parser.parse_args()
    repo = args.repo.resolve()
    try:
        path = args.manifest or (repo / MATRIX)
        manifest = json.loads(path.read_text(encoding="utf-8"))
        problems = check_manifest(repo, manifest)
        if problems:
            result = {"schema": 1, "engine_status": "FAIL", "release_accepted": False,
                      "errors": problems}
        else:
            host = ctest_results(args.ctest_junit)
            records = []
            if args.evidence:
                evidence = json.loads(args.evidence.read_text(encoding="utf-8"))
                if not isinstance(evidence, dict) or evidence.get("schema") != 1 or not isinstance(evidence.get("records"), list):
                    raise ValueError("invalid_evidence_schema")
                records = evidence["records"]
            device = device_results(repo, args.device_report, manifest["items"])
            result = evaluate(repo, manifest, records, host, device)
            result["source_sha"] = current_head(repo)
            if device["status"] in ("STALE", "FAIL"):
                result["errors"].append("invalid_device_provenance")
                result["engine_status"] = "FAIL"
    except (OSError, ValueError, TypeError, KeyError, ET.ParseError) as e:
        result = {"schema": 1, "engine_status": "FAIL", "release_accepted": False,
                  "errors": [type(e).__name__ + ":" + str(e)]}
    output = json.dumps(result, indent=2, ensure_ascii=False) + "\n"
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(output, encoding="utf-8")
    # A compact summary on stdout keeps CI logs manageable; full report can be uploaded.
    print(json.dumps({"engine_status": result["engine_status"],
                      "release_accepted": False, "summary": result.get("summary"),
                      "errors": result["errors"]}, ensure_ascii=False))
    if result["engine_status"] != "PASS":
        return 2
    return 3 if args.strict_acceptance else 0


if __name__ == "__main__":
    sys.exit(main())
