#!/usr/bin/env python3
"""Aggregate measured GitHub Actions job/step timings for POSTLAIN observability."""
import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import re
import urllib.request

RUN = re.compile(r"^[0-9]{1,20}$")
REPO = re.compile(r"^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
SHA = re.compile(r"^[0-9a-f]{40}$")


def duration(started, completed):
    if not started or not completed:
        return None
    try:
        a = datetime.fromisoformat(started.replace("Z", "+00:00"))
        b = datetime.fromisoformat(completed.replace("Z", "+00:00"))
    except (ValueError, TypeError):
        return None
    elapsed = (b - a).total_seconds()
    if elapsed < 0 or elapsed > 24 * 3600:
        return None
    return round(elapsed, 3)


def aggregate(jobs, sha, run, baseline=None):
    if not SHA.fullmatch(sha) or not RUN.fullmatch(str(run)):
        raise ValueError("invalid GitHub source identity")
    items = []
    for job in jobs:
        if not isinstance(job, dict):
            raise ValueError("invalid GitHub job")
        name = str(job.get("name", ""))[:160]
        if not name.startswith("(ANDROID)"):
            continue
        elapsed = duration(job.get("started_at"), job.get("completed_at"))
        steps = []
        for step in job.get("steps") or []:
            secs = duration(step.get("started_at"), step.get("completed_at"))
            if secs is not None:
                steps.append({
                    "name": str(step.get("name", ""))[:160],
                    "seconds": secs,
                    "conclusion": step.get("conclusion") or "IN_PROGRESS",
                })
        items.append({
            "name": name, "conclusion": job.get("conclusion") or "IN_PROGRESS",
            "runner_seconds": elapsed, "steps": steps,
        })
    complete = [j for j in items if j["conclusion"] not in ("skipped", "IN_PROGRESS")]
    successes = sum(j["conclusion"] == "success" for j in complete)
    result = {
        "schema": 1, "source": "github_actions_job_timeline",
        "run_id": str(run), "commit": sha,
        "generated_utc": datetime.now(timezone.utc).isoformat(),
        "jobs": items, "jobs_completed": len(complete),
        "jobs_successful": successes,
        "job_success_fraction": round(successes / len(complete), 4) if complete else None,
        "measured_runner_seconds": round(sum(
            j["runner_seconds"] for j in items if j["runner_seconds"] is not None
        ), 3),
        "billing": "NOT_MEASURED; runner_seconds is not billed minutes",
        "device_test": "NOT_RUN",
    }
    if baseline is not None:
        apk_job = next((j for j in items
                       if j["name"] == "(ANDROID) Build, verify and package APK"), None)
        current = apk_job and apk_job["runner_seconds"]
        previous = baseline.get("build_job_seconds")
        if isinstance(current, (int, float)) and isinstance(previous, (int, float)):
            result["baseline_comparison"] = {
                "baseline_run_id": baseline.get("run_id"),
                "previous_job_seconds": previous,
                "current_job_seconds": current,
                "delta_seconds": round(current - previous, 3),
                "cache_and_input_parity": "NOT_ESTABLISHED",
                "acceptance": "NO_AUTOMATIC_PERFORMANCE_PASS",
            }
    return result


def fetch_jobs(repo, run, token):
    if not REPO.fullmatch(repo) or not RUN.fullmatch(run):
        raise ValueError("invalid API path")
    if not token:
        raise ValueError("missing GitHub Actions read identity")
    url = f"https://api.github.com/repos/{repo}/actions/runs/{run}/jobs?per_page=100"
    request = urllib.request.Request(url, headers={
        "Authorization": "Bearer " + token,
        "Accept": "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "POSTLAIN-FORGE/2",
    })
    with urllib.request.urlopen(request, timeout=20) as response:
        payload = json.load(response)
    jobs = payload.get("jobs")
    if not isinstance(jobs, list) or payload.get("total_count", 0) > 100:
        raise ValueError("GitHub job results incomplete")
    return jobs


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    repo = os.environ["GITHUB_REPOSITORY"]
    run = os.environ["GITHUB_RUN_ID"]
    sha = os.environ["GITHUB_SHA"]
    baseline_path = Path("docs/engineering/reports/forge-baseline-2026-12-01.json")
    baseline = json.loads(baseline_path.read_text()) if baseline_path.is_file() else None
    report = aggregate(fetch_jobs(repo, run, os.environ.get("GH_TOKEN")), sha, run, baseline)
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, sort_keys=True, indent=2) + "\n", encoding="utf-8")
    print("FORGE measured jobs:", report["jobs_completed"],
          "runner_seconds:", report["measured_runner_seconds"])


if __name__ == "__main__":
    main()
