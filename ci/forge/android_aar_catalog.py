#!/usr/bin/env python3
"""Package Android Gradle library AARs with source-closure provenance.

This is a build-cache/assembly input; AARs are not signed dynamic modules.
"""
import argparse
import hashlib
import json
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path, PurePosixPath

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from repo_intelligence import analyze, dependency_graph

MAX_AAR = 250 * 1024 * 1024
MAX_EXPANDED = 500 * 1024 * 1024
MAX_ENTRIES = 30000
DIGEST = re.compile(r"^[0-9a-f]{64}$")
GLOBAL_INPUTS = (
    "kl7-gpu-system-app/build.gradle.kts",
    "kl7-gpu-system-app/settings.gradle.kts",
    "kl7-gpu-system-app/gradle.properties",
    "ci/forge/android_aar_catalog.py",
)
SHARED_PREFIXES = (
    "platform/core/",
    "platform/kmp-core/",
    "platform/experience/",
)


def tracked_git_objects(root=ROOT):
    output = subprocess.check_output(
        ["git", "ls-tree", "-r", "-z", "HEAD"], cwd=root
    )
    entries = []
    for raw in output.split(b"\0"):
        if not raw:
            continue
        header, path = raw.split(b"\t", 1)
        entries.append((path.decode("utf-8", "surrogateescape"),
                        header.decode("ascii")))
    return sorted(entries)


def source_fingerprints(modules, entries):
    order, _ = dependency_graph(modules)
    global_entries = sorted([
        (name, value) for name, value in entries
        if name in GLOBAL_INPUTS or name.startswith(SHARED_PREFIXES)
    ])
    fingerprints = {}
    for module in order:
        prefix = "kl7-gpu-system-app/modules/" + module + "/"
        own = sorted((name, value) for name, value in entries if name.startswith(prefix))
        if not own:
            raise ValueError("Module has no tracked input: " + module)
        sha = hashlib.sha256(("POSTLAIN_ANDROID_AAR_V1\0" + module).encode())
        for name, value in global_entries + own:
            sha.update(name.encode("utf-8", "surrogateescape") + b"\0")
            sha.update(value.encode("ascii") + b"\0")
        for dep in sorted(modules[module]["depends_on"]):
            sha.update(dep.encode() + b"\0" + fingerprints[dep].encode() + b"\0")
        fingerprints[module] = sha.hexdigest()
    return fingerprints


def validate_aar(path):
    if not path.is_file() or not 0 < path.stat().st_size <= MAX_AAR:
        raise ValueError("missing/oversized Android AAR: " + str(path))
    with zipfile.ZipFile(path) as archive:
        names = set()
        total_size = 0
        for entry in archive.infolist():
            name = entry.filename
            parts = PurePosixPath(name).parts
            if (not name or name.startswith("/") or "\\" in name
                    or ".." in parts or name.casefold() in names):
                raise ValueError("unsafe or duplicate AAR entry: " + name)
            names.add(name.casefold())
            if (entry.external_attr >> 16) & 0o170000 == 0o120000:
                raise ValueError("symlink in AAR: " + name)
            total_size += entry.file_size
            if len(names) > MAX_ENTRIES or total_size > MAX_EXPANDED:
                raise ValueError("oversized AAR entries: " + str(path))
        if "androidmanifest.xml" not in names:
            raise ValueError("AAR missing AndroidManifest.xml: " + str(path))
        if archive.testzip() is not None:
            raise ValueError("corrupt AAR: " + str(path))


def identity():
    modules = analyze()["modules"]
    if not 0 < len(modules) <= 64:
        raise ValueError("invalid Android module count")
    return modules, source_fingerprints(modules, tracked_git_objects())


def assemble(output):
    modules, fingerprints = identity()
    output = Path(output).resolve()
    output.mkdir(parents=True, exist_ok=True)
    (output / "aars").mkdir(exist_ok=True)
    rows = []
    for name in sorted(modules):
        src = ROOT / "kl7-gpu-system-app/modules" / name / "build/outputs/aar"
        found = sorted(p for p in src.glob("*-debug.aar") if p.is_file())
        if len(found) != 1:
            raise ValueError(f"Expected exactly one debug AAR for {name}: {found}")
        validate_aar(found[0])
        dest = output / "aars" / (name + ".aar")
        shutil.copyfile(found[0], dest)
        rows.append({
            "name": name, "path": "aars/" + name + ".aar",
            "bytes": dest.stat().st_size,
            "sha256": hashlib.sha256(dest.read_bytes()).hexdigest(),
            "source_fingerprint": fingerprints[name],
            "depends_on": sorted(modules[name]["depends_on"]),
        })
    manifest = {
        "schema": 1,
        "kind": "android_library_aars",
        "purpose": "CI_BUILD_CACHE_AND_ASSEMBLY_PROVENANCE",
        "runtime_hot_swap": False,
        "dependency_resolution": "GRADLE_PROJECT_SOURCE_UNTIL_BINARY_VARIANTS_VALIDATED",
        "modules": rows,
    }
    (output / "manifest.json").write_text(
        json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8"
    )
    verify(output)
    print("POSTLAIN FORGE verified Android AAR catalog:", len(rows), "modules")


def verify(output):
    output = Path(output).resolve()
    modules, fingerprints = identity()
    manifest = json.loads((output / "manifest.json").read_text(encoding="utf-8"))
    if (manifest.get("schema") != 1 or manifest.get("kind") != "android_library_aars"
            or manifest.get("purpose") != "CI_BUILD_CACHE_AND_ASSEMBLY_PROVENANCE"
            or manifest.get("runtime_hot_swap") is not False
            or manifest.get("dependency_resolution")
            != "GRADLE_PROJECT_SOURCE_UNTIL_BINARY_VARIANTS_VALIDATED"):
        raise ValueError("AAR catalog contract mismatch")
    rows = manifest.get("modules")
    if not isinstance(rows, list) or len(rows) != len(modules):
        raise ValueError("AAR catalog incomplete")
    seen = set()
    for row in rows:
        if not isinstance(row, dict):
            raise ValueError("invalid AAR catalog entry")
        name = row.get("name")
        if name not in modules or name in seen:
            raise ValueError("unknown/duplicate Android module: " + str(name))
        seen.add(name)
        expected_path = "aars/" + name + ".aar"
        if (row.get("path") != expected_path
                or row.get("source_fingerprint") != fingerprints[name]
                or row.get("depends_on") != sorted(modules[name]["depends_on"])):
            raise ValueError("stale Android module input or dependency: " + name)
        file = output / expected_path
        validate_aar(file)
        if (not isinstance(row.get("bytes"), int) or row["bytes"] != file.stat().st_size
                or not isinstance(row.get("sha256"), str)
                or not DIGEST.fullmatch(row["sha256"])
                or row["sha256"] != hashlib.sha256(file.read_bytes()).hexdigest()):
            raise ValueError("AAR hash/size mismatch: " + name)
    if seen != set(modules):
        raise ValueError("missing Android modules")
    print("POSTLAIN FORGE AAR source closure and SHA-256 PASS:", len(rows))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=("pack", "verify", "plan"))
    parser.add_argument("--output", default="build/forge/android-aar")
    args = parser.parse_args()
    if args.action == "plan":
        modules, fingerprints = identity()
        print(json.dumps({
            "dependency_order": dependency_graph(modules)[0],
            "fingerprints": fingerprints,
        }, sort_keys=True))
    elif args.action == "pack":
        assemble(args.output)
    else:
        verify(args.output)


if __name__ == "__main__":
    main()
