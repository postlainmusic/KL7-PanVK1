#!/usr/bin/env python3
"""Fail-closed POSTLAIN FORGE selective planner using independent release baselines.

A remote build decision is advisory. GitHub CI still verifies every new artifact.
"""
import argparse
import base64
import fnmatch
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import urllib.request

ROOT = Path(__file__).resolve().parents[2]
MISSING = "UNPUBLISHED_FIRST_RUN"
APK_PATTERNS = (
    "kl7-gpu-system-app/**", "platform/core/**", "platform/kmp-core/**", "platform/experience/**",
    "design-system/**", "appicon/**", ".github/workflows/postlain-build.yml",
    # Binary assembly tooling changes require an APK verification even when the
    # Android Java/Kotlin sources did not change.
    "ci/forge/autorepair.py", "ci/modular/detect_changes.py", "tools/repo_intelligence.py",
    "ci/verify_repo_structure.py", "ci/verify_console_architecture.py",
)
LOCALE_PREFIX = "kl7-gpu-system-app/app/src/main/assets/lingua/"
PACKAGE_BUILDER = "ci/modular/package_module.py"
MODULE_PATTERNS = {
    "panvk-kl7": (
        "meson.build", "meson.options", "src/**", "include/**", "subprojects/**",
        "ci/gpu/**", ".github/actions/postlain-panvk/**", PACKAGE_BUILDER,
    ),
    "analyzer-rules": (
        "tools/postlain_analyzer/**", "ci/modular/analyzer_rules.json",
        "ci/modular/package_module.py",
    ),
    "lingua-en": (
        LOCALE_PREFIX + "en.json", LOCALE_PREFIX + "system/en.json",
        "ci/modular/compose_locale.py", PACKAGE_BUILDER,
    ),
    "lingua-vi": (
        LOCALE_PREFIX + "vi.json", LOCALE_PREFIX + "system/vi.json",
        "ci/modular/compose_locale.py", PACKAGE_BUILDER,
    ),
    "theme-postlain": (
        "ci/modular/theme_postlain.json", PACKAGE_BUILDER,
    ),
    "experience-postlain": ("ci/modular/experience_postlain.json", PACKAGE_BUILDER),
}
MODULE_DEPS = {module_id: () for module_id in MODULE_PATTERNS}
MODULE_ENDPOINT = "https://postlain-continuum.postlain-music.workers.dev/v3/android/developer/modules/manifest"
APK_ENDPOINT = "https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/release"
HEX_SHA = re.compile(r"^[0-9a-f]{40}$")


def sh(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT, text=True).strip()


def fetch_json(url):
    request = urllib.request.Request(url, headers={
        "User-Agent": "POSTLAIN-FORGE/2", "Accept": "application/json",
        "Cache-Control": "no-cache",
    })
    with urllib.request.urlopen(request, timeout=15) as response:
        return json.load(response)


def ancestor_commit(value):
    if not isinstance(value, str) or not HEX_SHA.fullmatch(value):
        return None
    try:
        sh("merge-base", "--is-ancestor", value, "HEAD")
    except subprocess.CalledProcessError:
        return None
    return value


def get_baselines():
    apk_base, module_base, sources = None, None, {}
    try:
        apk_base = ancestor_commit(fetch_json(APK_ENDPOINT).get("commit"))
    except (OSError, ValueError, TypeError, KeyError) as error:
        print("FORGE APK baseline unavailable:", type(error).__name__)
    try:
        signed = fetch_json(MODULE_ENDPOINT)
        if signed.get("purpose") != "postlain-modules-v1":
            raise ValueError("module_envelope_mismatch")
        if not isinstance(signed.get("payload"), str) or len(signed["payload"]) > 131072:
            raise ValueError("invalid_manifest_size")
        raw = base64.b64decode(signed["payload"], validate=True)
        manifest = json.loads(raw)
        if manifest.get("purpose") != "postlain-modules-v1":
            raise ValueError("invalid_manifest_purpose")
        module_base = ancestor_commit(manifest.get("commit"))
        if module_base:
            for entry in manifest.get("modules", []):
                if isinstance(entry, dict) and entry.get("id") in MODULE_PATTERNS:
                    sources[entry["id"]] = {"commit": ancestor_commit(entry.get("sourceCommit")),
                                            "fingerprint": entry.get("sourceFingerprint")}
    except (OSError, ValueError, TypeError, KeyError) as error:
        print("FORGE module baseline unavailable:", type(error).__name__)
    return apk_base, module_base, sources


def changed(base):
    if not base:
        return [MISSING]
    return [line for line in sh("diff", "--no-renames", "--name-only", base, "HEAD").splitlines() if line]


def matching(paths, patterns):
    return any(fnmatch.fnmatchcase(path, pat) for path in paths for pat in patterns)


def affects_apk(files):
    return MISSING in files or matching(
        [p for p in files if not p.startswith(LOCALE_PREFIX)], APK_PATTERNS
    )


def affected_module_ids(files, baseline_known=True):
    if not baseline_known or MISSING in files:
        return set(MODULE_PATTERNS)
    return {name for name, patterns in MODULE_PATTERNS.items() if matching(files, patterns)}


def transitive_dependents(graph, initial):
    reverse = {name: set() for name in graph}
    for name, children in graph.items():
        for dependency in children:
            if dependency not in graph:
                raise ValueError("unknown dependency: " + dependency)
            reverse[dependency].add(name)
    affected = set(initial)
    stack = list(initial)
    while stack:
        for dependent in reverse[stack.pop()]:
            if dependent not in affected:
                affected.add(dependent)
                stack.append(dependent)
    return affected


def classify(apk_files, module_files, apk_base, module_base, event="push", ref="",
             per_module_files=None):
    force_apk = event == "workflow_dispatch" or ref.startswith("refs/tags/v")
    if per_module_files is None:
        per_module_files = {name: module_files for name in MODULE_PATTERNS}
    selected = set()
    for name, paths in per_module_files.items():
        if name not in MODULE_PATTERNS:
            raise ValueError("unknown module: " + name)
        if name != "panvk-kl7" and (MISSING in paths or matching(paths, MODULE_PATTERNS[name])):
            selected.add(name)
    selected = transitive_dependents(MODULE_DEPS, selected)
    locales = [code for code in ("en", "vi") if "lingua-" + code in selected]
    return {
        "apk": force_apk or affects_apk(apk_files),
        "driver": False,
        "analyzer": "analyzer-rules" in selected,
        "lingua": bool(locales),
        "theme": "theme-postlain" in selected,
        "experience": "experience-postlain" in selected,
        "locales": locales,
        "apk_publish_ok": bool(apk_base),
        "module_publish_ok": bool(module_base),
        "changed_modules": sorted(selected),
    }


def fingerprint_entries():
    raw = subprocess.check_output(["git", "ls-tree", "-r", "-z", "HEAD"], cwd=ROOT)
    entries = []
    for item in raw.split(b"\0"):
        if not item:
            continue
        header, path = item.split(b"\t", 1)
        entries.append((path.decode("utf-8", "surrogateescape"),
                        header.decode("ascii")))
    return entries


def source_fingerprint(module_id, entries=None):
    if module_id not in MODULE_PATTERNS:
        raise ValueError("unknown module")
    entries = entries if entries is not None else fingerprint_entries()
    digest = hashlib.sha256(("postlain-forge-source-v1\0" + module_id + "\0").encode())
    for path, git_object in sorted(entries):
        if matching([path], MODULE_PATTERNS[module_id]):
            digest.update(path.encode("utf-8", "surrogateescape"))
            digest.update(b"\0")
            digest.update(git_object.encode("ascii"))
            digest.update(b"\0")
    for dependency in sorted(MODULE_DEPS[module_id]):
        digest.update(dependency.encode() + b"\0")
        digest.update(source_fingerprint(dependency, entries).encode())
    return digest.hexdigest()


def android_impact(paths):
    import sys
    sys.path.insert(0, str(ROOT / "tools"))
    from repo_intelligence import analyze, impacted_modules, dependency_graph
    topology = analyze()
    states = json.loads((ROOT / "ci/forge/module_lifecycle.json").read_text(encoding="utf-8"))
    suspended = {name for name, state in states["modules"].items() if state == "SUSPENDED"}
    active = {name: item for name, item in topology["modules"].items() if name not in suspended}
    order, _ = dependency_graph(active)
    return {
        "modules": impacted_modules(active, paths),
        "module_count": len(active),
        "dependency_order": order,
        "suspended": sorted(suspended),
        "graph_source": "real_gradle_project_edges_and_forge_lifecycle",
    }


def plan(event, ref):
    apk_base, module_base, module_sources = get_baselines()
    try:
        parent = sh("rev-parse", "HEAD^")
    except subprocess.CalledProcessError:
        parent = None
    apk_files = changed(apk_base or parent)
    module_files = changed(module_base or parent)
    fingerprints = {name: source_fingerprint(name) for name in MODULE_PATTERNS}
    by_module = {}
    for module_id in MODULE_PATTERNS:
        previous = module_sources.get(module_id) or {}
        fingerprint = previous.get("fingerprint")
        if isinstance(fingerprint, str) and re.fullmatch(r"[0-9a-f]{64}", fingerprint):
            by_module[module_id] = [] if fingerprints[module_id] == fingerprint else [MISSING]
        else:
            by_module[module_id] = changed(previous.get("commit") or module_base or parent)
    result = classify(apk_files, module_files, apk_base, module_base, event, ref, by_module)
    return {
        "schema": 2, "source": "committed_git_tree_and_release_baselines",
        "commit": sh("rev-parse", "HEAD"), "plan": result,
        "baselines": {"apk": apk_base, "modules": module_base, "per_module": module_sources},
        "fingerprints": fingerprints,
        "android_impact": android_impact(apk_files),
        "changed_paths": {"apk": apk_files[:500], "modules": module_files[:500]},
        "evidence": {"device": "NOT_RUN", "artifact": "NOT_BUILT"},
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--fingerprint", choices=sorted(MODULE_PATTERNS))
    args = parser.parse_args()
    if args.fingerprint:
        print(source_fingerprint(args.fingerprint))
        return
    report = plan(os.getenv("GITHUB_EVENT_NAME", "push"), os.getenv("GITHUB_REF", ""))
    print("FORGE PLAN:", json.dumps(report["plan"], sort_keys=True))
    output = os.getenv("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as handle:
            for key, value in report["plan"].items():
                encoded = (str(value).lower() if isinstance(value, bool)
                           else json.dumps(value, separators=(",", ":")))
                handle.write(f"{key}={encoded}\n")
    destination = os.getenv("POSTLAIN_FORGE_PLAN")
    if destination:
        path = Path(destination)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    if not report["plan"]["apk_publish_ok"] or not report["plan"]["module_publish_ok"]:
        print("FORGE: unknown release baseline blocks publication, not conservative builds")


if __name__ == "__main__":
    main()
