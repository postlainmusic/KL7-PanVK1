#!/usr/bin/env python3
"""Fail-closed, source-keyed incremental Android AAR catalog for POSTLAIN FORGE.

Cinema is a pinned binary. Missing/changed Cinema always stops the build.
AAR packages are CI build inputs, not independent runtime update modules.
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
)
PLATFORM_INPUTS = {
    "platform-core": "platform/core/",
    "platform-experience": "platform/experience/",
    "platform-kmp-core": "platform/kmp-core/",
}
FROZEN_CINEMA = {
    "source_tree": "c4f3b40125136193e7457688eceedc8a51f789ae",
    "source_fingerprint": "c92453668f2aefd6fde71928c502e55de9a832d40bfcafd5a8a3c2577e4165b3",
    "sha256": "ce202ef092e69a548a58afe61ba19c1f176cf96286e066c2bba0224388227cdb",
    "bytes": 85634,
    "artifact_run": 46704692638,
}


def tracked_git_objects(root=ROOT):
    output = subprocess.check_output(["git", "ls-tree", "-r", "-z", "HEAD"], cwd=root)
    entries = []
    for item in output.split(b"\0"):
        if not item:
            continue
        header, path = item.split(b"\t", 1)
        entries.append((path.decode("utf-8", "surrogateescape"), header.decode("ascii")))
    return sorted(entries)


def check_frozen_cinema_source(root=ROOT):
    tree = subprocess.check_output([
        "git", "rev-parse", "HEAD:kl7-gpu-system-app/modules/cinema"
    ], cwd=root, text=True).strip()
    if tree != FROZEN_CINEMA["source_tree"]:
        raise ValueError("CINEMA_LOCKED: Cinema source changed; owner must explicitly approve unlocking")
    return tree


def source_fingerprints(modules, entries):
    order, _ = dependency_graph(modules)
    globals_ = sorted((path, value) for path, value in entries if path in GLOBAL_INPUTS)
    fingerprints = {}
    for name in order:
        prefix = "kl7-gpu-system-app/modules/" + name + "/"
        own = sorted((p, v) for p, v in entries if p.startswith(prefix))
        if not own:
            raise ValueError("module has no committed source: " + name)
        direct_platforms = set(modules[name].get("platform_deps", []))
        if "platform-core" in direct_platforms or "platform-experience" in direct_platforms:
            direct_platforms.add("platform-kmp-core")
        platform_entries = sorted((p, v) for p, v in entries
                                  if any(p.startswith(PLATFORM_INPUTS[k])
                                         for k in direct_platforms))
        digest = hashlib.sha256(("POSTLAIN_ANDROID_AAR_V2\0" + name + "\0").encode())
        for path, value in globals_ + platform_entries + own:
            digest.update(path.encode("utf-8", "surrogateescape") + b"\0")
            digest.update(value.encode("ascii") + b"\0")
        for dependency in sorted(modules[name]["depends_on"]):
            digest.update(dependency.encode() + b"\0" + fingerprints[dependency].encode() + b"\0")
        fingerprints[name] = digest.hexdigest()
    return fingerprints


def validate_aar(path):
    if not path.is_file() or not 0 < path.stat().st_size <= MAX_AAR:
        raise ValueError("missing or oversized AAR: " + str(path))
    with zipfile.ZipFile(path) as archive:
        names = set()
        expanded = 0
        for entry in archive.infolist():
            path_parts = PurePosixPath(entry.filename).parts
            if (not entry.filename or entry.filename.startswith("/")
                    or "\\" in entry.filename or ".." in path_parts
                    or entry.filename.casefold() in names):
                raise ValueError("unsafe or duplicate AAR entry")
            names.add(entry.filename.casefold())
            if (entry.external_attr >> 16) & 0o170000 == 0o120000:
                raise ValueError("symlink inside AAR")
            expanded += entry.file_size
            if len(names) > MAX_ENTRIES or expanded > MAX_EXPANDED:
                raise ValueError("oversized AAR archive")
        if "androidmanifest.xml" not in names or archive.testzip() is not None:
            raise ValueError("invalid Android AAR")


def digest_file(path):
    sha = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1048576), b""):
            sha.update(block)
    return sha.hexdigest()


def check_frozen_cinema_binary(path):
    validate_aar(path)
    if (path.stat().st_size != FROZEN_CINEMA["bytes"]
            or digest_file(path) != FROZEN_CINEMA["sha256"]):
        raise ValueError("CINEMA_LOCKED: incorrect pinned Cinema AAR")
    return path


def identity():
    modules = analyze()["modules"]
    if not 0 < len(modules) <= 64 or "cinema" not in modules:
        raise ValueError("invalid Android module graph")
    check_frozen_cinema_source()
    fingerprints = source_fingerprints(modules, tracked_git_objects())
    fingerprints["cinema"] = FROZEN_CINEMA["source_fingerprint"]
    return modules, fingerprints


def baseline_rows(directory, required=False):
    directory = Path(directory) if directory else None
    if not directory or not (directory / "manifest.json").is_file():
        if required:
            raise ValueError("CINEMA_LOCKED: no verified baseline AAR artifact")
        return {}
    manifest = json.loads((directory / "manifest.json").read_text(encoding="utf-8"))
    if (manifest.get("schema") not in (1, 2)
            or manifest.get("kind") != "android_library_aars"
            or manifest.get("runtime_hot_swap") is not False):
        raise ValueError("unsupported baseline AAR catalog")
    rows = manifest.get("modules")
    if not isinstance(rows, list) or len(rows) > 64:
        raise ValueError("invalid baseline entries")
    found = {}
    for row in rows:
        if not isinstance(row, dict):
            raise ValueError("invalid baseline AAR row")
        name = row.get("name")
        if (not isinstance(name, str) or not re.fullmatch(r"[a-z0-9-]{1,48}", name)
                or name in found or row.get("path") != f"aars/{name}.aar"):
            raise ValueError("unsafe baseline AAR path")
        path = directory / row["path"]
        validate_aar(path)
        if (not isinstance(row.get("bytes"), int) or path.stat().st_size != row["bytes"]
                or not isinstance(row.get("sha256"), str)
                or not DIGEST.fullmatch(row["sha256"])
                or digest_file(path) != row["sha256"]):
            raise ValueError("invalid baseline AAR checksum")
        found[name] = row
    frozen = found.get("cinema")
    if (not frozen or frozen.get("sha256") != FROZEN_CINEMA["sha256"]
            or frozen.get("bytes") != FROZEN_CINEMA["bytes"]
            or frozen.get("source_fingerprint") != FROZEN_CINEMA["source_fingerprint"]):
        raise ValueError("CINEMA_LOCKED: verified historical Cinema artifact missing")
    check_frozen_cinema_binary(directory / "aars/cinema.aar")
    return found


def changed_modules(modules, fingerprints, baseline):
    changed = []
    for name in sorted(modules):
        if name == "cinema":
            continue
        prior = baseline.get(name)
        if (not prior or prior.get("source_fingerprint") != fingerprints[name]
                or prior.get("depends_on") != sorted(modules[name]["depends_on"])):
            changed.append(name)
    return changed


def pack(output, baseline_dir):
    modules, fingerprints = identity()
    previous = baseline_rows(baseline_dir, required=True)
    output = Path(output)
    (output / "aars").mkdir(parents=True, exist_ok=True)
    dirty = set(changed_modules(modules, fingerprints, previous))
    rows = []
    for name in sorted(modules):
        prior = previous.get(name)
        if name == "cinema" or name not in dirty:
            if prior is None:
                raise ValueError("missing retained AAR: " + name)
            source = Path(baseline_dir) / f"aars/{name}.aar"
        else:
            found = sorted((ROOT / "kl7-gpu-system-app/modules" / name /
                            "build/outputs/aar").glob("*-debug.aar"))
            if len(found) != 1:
                raise ValueError("expected one newly built AAR: " + name)
            source = found[0]
        validate_aar(source)
        target = output / f"aars/{name}.aar"
        shutil.copyfile(source, target)
        if name == "cinema":
            check_frozen_cinema_binary(target)
        rows.append({
            "name": name, "path": f"aars/{name}.aar", "bytes": target.stat().st_size,
            "sha256": digest_file(target),
            "source_fingerprint": fingerprints[name],
            "depends_on": sorted(modules[name]["depends_on"]),
            "frozen": name == "cinema",
        })
    manifest = {
        "schema": 2, "kind": "android_library_aars",
        "purpose": "CI_BUILD_CACHE_AND_ASSEMBLY_PROVENANCE",
        "runtime_hot_swap": False,
        "dependency_resolution": "GRADLE_PROJECT_SOURCE_EXCEPT_FROZEN_CINEMA",
        "frozen_cinema_sha256": FROZEN_CINEMA["sha256"],
        "modules": rows,
    }
    (output / "manifest.json").write_text(
        json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8"
    )
    verify(output)
    print("POSTLAIN FORGE AAR catalog:", len(rows), "modules,", len(dirty), "built")


def verify(output):
    modules, fingerprints = identity()
    rows = baseline_rows(output, required=True)
    manifest = json.loads((Path(output) / "manifest.json").read_text(encoding="utf-8"))
    if (manifest.get("schema") != 2
            or manifest.get("purpose") != "CI_BUILD_CACHE_AND_ASSEMBLY_PROVENANCE"
            or manifest.get("dependency_resolution")
            != "GRADLE_PROJECT_SOURCE_EXCEPT_FROZEN_CINEMA"
            or manifest.get("frozen_cinema_sha256") != FROZEN_CINEMA["sha256"]
            or set(rows) != set(modules)):
        raise ValueError("current AAR catalog incomplete or invalid")
    for name, row in rows.items():
        if (row.get("source_fingerprint") != fingerprints[name]
                or row.get("depends_on") != sorted(modules[name]["depends_on"])
                or row.get("frozen") is not (name == "cinema")):
            raise ValueError("outdated/modified module: " + name)
    print("POSTLAIN FORGE AAR checksums, source inputs and Cinema lock PASS")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=("plan", "tasks", "pack", "verify", "baseline"))
    parser.add_argument("--baseline", default="")
    parser.add_argument("--output", default="build/forge/android-aar")
    args = parser.parse_args()
    modules, fingerprints = identity()
    if args.action == "baseline":
        baseline_rows(args.output, required=True)
        print("POSTLAIN FORGE historical AAR catalog PASS")
    elif args.action in ("plan", "tasks"):
        previous = baseline_rows(args.baseline, required=True)
        changed = changed_modules(modules, fingerprints, previous)
        if args.action == "tasks":
            print(" ".join(f":modules:{n}:assembleDebug" for n in changed))
        else:
            print(json.dumps({"changed": changed, "skipped": sorted(set(modules) -
                              set(changed)), "frozen": ["cinema"],
                              "fingerprints": fingerprints}, sort_keys=True))
    elif args.action == "pack":
        pack(args.output, args.baseline)
    else:
        verify(args.output)


if __name__ == "__main__":
    main()
