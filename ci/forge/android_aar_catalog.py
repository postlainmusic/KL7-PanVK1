#!/usr/bin/env python3
"""POSTLAIN FORGE: source-keyed Android AAR planning, respecting module lifecycle.

SUSPENDED modules remain in the repository but are excluded from Gradle/APK.
No prebuilt Cinema artifact or Cinema compilation is needed.
"""
import argparse
import hashlib
import io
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

LIFECYCLE_FILE = ROOT / "ci/forge/module_lifecycle.json"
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
STATES = frozenset(("ACTIVE", "FROZEN", "SUSPENDED"))


def lifecycle_policy():
    """Explicit lifecycle policy, including suspended modules absent from Gradle."""
    data = json.loads(LIFECYCLE_FILE.read_text(encoding="utf-8"))
    return data["modules"]


def lifecycle():
    data = json.loads(LIFECYCLE_FILE.read_text(encoding="utf-8"))
    if data.get("schema") != 1 or data.get("default") != "ACTIVE":
        raise ValueError("Invalid FORGE module lifecycle schema")
    policy = data.get("modules")
    if not isinstance(policy, dict) or policy.get("cinema") != "SUSPENDED":
        raise ValueError("CINEMA_SUSPENDED: Cinema must not enter this APK build")
    known = set(analyze()["modules"])
    # SUSPENDED modules can be absent from Gradle intentionally.
    # Keep the policy explicit without admitting them to the active build.
    known_with_suspended = known | {name for name, state in policy.items() if state == "SUSPENDED"}
    if set(policy) - known_with_suspended or any(state not in STATES for state in policy.values()):
        raise ValueError("Invalid module lifecycle name or state")
    # FROZEN is a future state; unlike SUSPENDED it needs a separately
    # verified binary repository before it is safe to consume.
    if "FROZEN" in policy.values():
        raise ValueError("FROZEN modules require verified binary substitution, not source builds")
    return {name: policy.get(name, "ACTIVE") for name in sorted(known)}


def active_modules():
    all_modules = analyze()["modules"]
    states = lifecycle()
    active = {name: info for name, info in all_modules.items()
              if states[name] == "ACTIVE"}
    for name, info in active.items():
        for dep in info["depends_on"]:
            if dep not in active:
                raise ValueError("Active module " + name + " depends on suspended " + dep)
    dependency_graph(active)
    return active


def tracked_git_objects(root=ROOT):
    raw = subprocess.check_output(["git", "ls-tree", "-r", "-z", "HEAD"], cwd=root)
    entries = []
    for item in raw.split(b"\0"):
        if not item:
            continue
        header, path = item.split(b"\t", 1)
        entries.append((path.decode("utf-8", "surrogateescape"),
                        header.decode("ascii")))
    return sorted(entries)


def source_fingerprints(modules, entries):
    order, _ = dependency_graph(modules)
    globals_ = sorted((p, v) for p, v in entries if p in GLOBAL_INPUTS)
    fingerprints = {}
    platform_dependencies = {}
    for name in order:
        prefix = "kl7-gpu-system-app/modules/" + name + "/"
        own = sorted((p, v) for p, v in entries if p.startswith(prefix))
        if not own:
            raise ValueError("Module missing tracked source: " + name)
        # Include the whole transitive platform closure, not just this module's
        # direct Gradle edges. Otherwise a platform change can leave upstream
        # AAR cache entries stale when reached through Core/UI/Android Host.
        platform_closure = set(modules[name].get("platform_deps", []))
        for dep in modules[name]["depends_on"]:
            platform_closure.update(platform_dependencies[dep])
        if "platform-core" in platform_closure or "platform-experience" in platform_closure:
            platform_closure.add("platform-kmp-core")
        platform_dependencies[name] = platform_closure
        platforms = sorted((p, v) for p, v in entries
                           if any(p.startswith(PLATFORM_INPUTS[k])
                                  for k in platform_closure))
        digest = hashlib.sha256(("POSTLAIN_ANDROID_AAR_V3\0" + name + "\0").encode())
        for path, git_object in globals_ + platforms + own:
            digest.update(path.encode("utf-8", "surrogateescape") + b"\0")
            digest.update(git_object.encode("ascii") + b"\0")
        for dep in sorted(modules[name]["depends_on"]):
            digest.update(dep.encode() + b"\0" + fingerprints[dep].encode() + b"\0")
        fingerprints[name] = digest.hexdigest()
    return fingerprints


def validate_aar(path):
    path = Path(path)
    if not path.is_file() or not 0 < path.stat().st_size <= MAX_AAR:
        raise ValueError("Missing or oversized Android AAR: " + str(path))
    with zipfile.ZipFile(path) as archive:
        entries = set()
        total = 0
        for item in archive.infolist():
            name = item.filename
            if (not name or name.startswith("/") or "\\" in name
                    or ".." in PurePosixPath(name).parts
                    or name.casefold() in entries):
                raise ValueError("Unsafe/duplicate AAR ZIP entry: " + name)
            entries.add(name.casefold())
            if (item.external_attr >> 16) & 0o170000 == 0o120000:
                raise ValueError("Symlink in AAR")
            total += item.file_size
            if total > MAX_EXPANDED or len(entries) > MAX_ENTRIES:
                raise ValueError("Oversized AAR contents")
        if "androidmanifest.xml" not in entries or archive.testzip() is not None:
            raise ValueError("Corrupt or incomplete Android AAR")
        # The platform-kmp-core Maven JAR is the single runtime owner.
        # Android Gradle embeds direct local implementation(files(JAR)) into AAR libs/,
        # which otherwise duplicates Portable Core types at APK dex merge.
        for item in archive.namelist():
            if item == "classes.jar" or (item.startswith("libs/") and item.endswith(".jar")):
                with zipfile.ZipFile(io.BytesIO(archive.read(item))) as nested:
                    if any(member.startswith("com/postlain/foundation/")
                           and member.endswith(".class") for member in nested.namelist()):
                        raise ValueError("Portable KMP Core bundled inside Android AAR: " + str(path))


def digest_file(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as handle:
        for block in iter(lambda: handle.read(1048576), b""):
            digest.update(block)
    return digest.hexdigest()


def identity():
    modules = active_modules()
    if len(modules) != 14 or "android-host" not in modules or "cinema" in modules:
        raise ValueError("CINEMA_SUSPENDED: unexpected active Cinema module")
    return modules, source_fingerprints(modules, tracked_git_objects())


def baseline_rows(directory, required=False):
    directory = Path(directory) if directory else None
    if not directory or not (directory / "manifest.json").is_file():
        if required:
            raise ValueError("Missing previous module artifact catalog")
        return {}
    manifest = json.loads((directory / "manifest.json").read_text(encoding="utf-8"))
    if (manifest.get("schema") not in (1, 2, 3)
            or manifest.get("kind") != "android_library_aars"
            or manifest.get("runtime_hot_swap") is not False):
        raise ValueError("Untrusted baseline manifest")
    rows = manifest.get("modules")
    if not isinstance(rows, list) or not 0 < len(rows) <= 64:
        raise ValueError("Invalid baseline AAR catalog")
    result = {}
    for row in rows:
        if not isinstance(row, dict):
            raise ValueError("Malformed baseline entry")
        name = row.get("name")
        if (not isinstance(name, str)
                or not re.fullmatch(r"[a-z0-9-]{1,48}", name)
                or name in result or row.get("path") != "aars/" + name + ".aar"):
            raise ValueError("Unsafe baseline AAR identity")
        source = directory / row["path"]
        validate_aar(source)
        if (type(row.get("bytes")) is not int or source.stat().st_size != row["bytes"]
                or not isinstance(row.get("sha256"), str)
                or not DIGEST.fullmatch(row["sha256"])
                or digest_file(source) != row["sha256"]):
            raise ValueError("Baseline AAR integrity mismatch: " + name)
        result[name] = row
    return result


def changed_modules(modules, fingerprints, baseline):
    changed = []
    for name in sorted(modules):
        previous = baseline.get(name)
        if (previous is None or previous.get("source_fingerprint") != fingerprints[name]
                or previous.get("depends_on") != sorted(modules[name]["depends_on"])):
            changed.append(name)
    return changed


def pack(output, baseline):
    modules, fingerprints = identity()
    previous = baseline_rows(baseline)
    dirty = set(changed_modules(modules, fingerprints, previous))
    output = Path(output)
    (output / "aars").mkdir(parents=True, exist_ok=True)
    rows = []
    for name in sorted(modules):
        if name in dirty:
            root = ROOT / "kl7-gpu-system-app/modules" / name / "build/outputs/aar"
            found = sorted(root.glob("*-debug.aar"))
            if len(found) != 1:
                raise ValueError("Expected built debug AAR: " + name)
            source = found[0]
        else:
            source = Path(baseline) / "aars" / (name + ".aar")
        validate_aar(source)
        target = output / "aars" / (name + ".aar")
        shutil.copyfile(source, target)
        rows.append({
            "name": name, "path": "aars/" + name + ".aar",
            "bytes": target.stat().st_size,
            "sha256": digest_file(target),
            "source_fingerprint": fingerprints[name],
            "depends_on": sorted(modules[name]["depends_on"]),
        })
    manifest = {
        "schema": 3, "kind": "android_library_aars",
        "purpose": "CI_BUILD_CACHE_AND_ASSEMBLY_PROVENANCE",
        "runtime_hot_swap": False,
        "dependency_resolution": "GRADLE_PROJECT_SOURCE_ACTIVE_ONLY",
        "lifecycle": {"cinema": "SUSPENDED"},
        "modules": rows,
    }
    (output / "manifest.json").write_text(
        json.dumps(manifest, sort_keys=True, indent=2) + "\n", encoding="utf-8"
    )
    verify(output)
    print("POSTLAIN FORGE catalog verified: " + str(len(rows)) +
          " active modules; built " + str(len(dirty)) + "; Cinema SUSPENDED")


def verify(output):
    modules, fingerprints = identity()
    catalog = json.loads((Path(output) / "manifest.json").read_text(encoding="utf-8"))
    rows = baseline_rows(output, required=True)
    if (catalog.get("schema") != 3
            or catalog.get("purpose") != "CI_BUILD_CACHE_AND_ASSEMBLY_PROVENANCE"
            or catalog.get("dependency_resolution") != "GRADLE_PROJECT_SOURCE_ACTIVE_ONLY"
            or catalog.get("lifecycle") != {"cinema": "SUSPENDED"}
            or set(rows) != set(modules)):
        raise ValueError("Incomplete active AAR catalog or suspended Cinema included")
    for name, row in rows.items():
        if (row["source_fingerprint"] != fingerprints[name]
                or row["depends_on"] != sorted(modules[name]["depends_on"])):
            raise ValueError("Stale Android module: " + name)
    print("POSTLAIN FORGE active AAR catalog integrity PASS; Cinema absent")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=("plan", "tasks", "pack", "verify", "baseline"))
    parser.add_argument("--baseline", default="")
    parser.add_argument("--output", default="build/forge/android-aar")
    args = parser.parse_args()
    if args.action == "baseline":
        print("Baseline AARs verified:", len(baseline_rows(args.output, required=True)))
        return
    modules, fingerprints = identity()
    if args.action in ("plan", "tasks"):
        old = baseline_rows(args.baseline)
        changed = changed_modules(modules, fingerprints, old)
        if args.action == "tasks":
            print(" ".join(":modules:" + name + ":assembleDebug" for name in changed))
        else:
            print(json.dumps({
                "active": sorted(modules), "changed": changed,
                "skipped": sorted(set(modules) - set(changed)),
                "suspended": ["cinema"], "fingerprints": fingerprints,
            }, sort_keys=True))
    elif args.action == "pack":
        pack(args.output, args.baseline)
    else:
        verify(args.output)


if __name__ == "__main__":
    main()
