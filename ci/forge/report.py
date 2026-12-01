#!/usr/bin/env python3
"""Sanitized, machine-readable FORGE build evidence for GitHub Actions artifacts."""
import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import re


def compile_report(lines, cache, commit, run_id):
    stages = []
    for line in lines[:200]:
        record = json.loads(line)
        if not (isinstance(record.get("stage"), str)
                and re.fullmatch(r"[a-z][a-z0-9_]{0,63}", record["stage"])
                and isinstance(record.get("seconds"), (int, float))
                and 0 <= record["seconds"] <= 24 * 3600
                and isinstance(record.get("exit_code"), int)):
            raise ValueError("invalid stage metric")
        stages.append({"stage": record["stage"], "seconds": record["seconds"],
                       "exit_code": record["exit_code"]})
    if len(lines) > 200:
        raise ValueError("too many stages")
    return {
        "schema": 1,
        "source": "github_actions_measured_monotonic_steps",
        "commit": commit if re.fullmatch(r"[a-f0-9]{40}", commit) else "local",
        "workflow_run_id": run_id if re.fullmatch(r"[0-9]{1,20}", run_id) else "local",
        "generated_at_utc": datetime.now(timezone.utc).isoformat(),
        "stages": stages,
        "measured_stages_total_seconds": round(sum(s["seconds"] for s in stages), 3),
        "cache": {
            name: (status if status in ("hit", "miss", "unavailable") else "unknown")
            for name, status in cache.items()
        },
        "gradle_profile": "artifact/gradle-profile/*.html",
        "unmeasured_steps": "Consult GitHub job timing API",
        "apk_build": "NOT_ATTESTED_BY_THIS_REPORT",
        "device_test": "NOT_RUN",
        "acceptance": "NOT_CLAIMED",
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    metrics = Path(os.getenv("POSTLAIN_FORGE_METRICS", ""))
    if not os.getenv("POSTLAIN_FORGE_METRICS"):
        raw = []
    else:
        raw = metrics.read_text(encoding="utf-8").splitlines() if metrics.is_file() else []
    cache = {
        "android_build_outputs": os.getenv("FORGE_APK_CACHE", "unavailable"),
        "android_module_aar_cache": os.getenv("FORGE_ANDROID_AAR_CACHE", "unavailable"),
        "shader_artifacts": os.getenv("FORGE_SHADER_CACHE", "unavailable"),
        "gradle_dependency_cache": "unavailable",
        "gradle_configuration_cache": "unavailable",
    }
    report = compile_report(raw, cache, os.getenv("GITHUB_SHA", "local"),
                            os.getenv("GITHUB_RUN_ID", "local"))
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n",
                      encoding="utf-8")
    print("FORGE report:", output, "stages:", len(report["stages"]))


if __name__ == "__main__":
    main()
