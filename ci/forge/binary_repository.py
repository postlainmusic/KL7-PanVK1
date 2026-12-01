#!/usr/bin/env python3
"""POSTLAIN FORGE offline Maven AAR/JAR repository for binary-only APK assembly.

Consumes a verified active-module AAR catalog (including the Android host). Generates Maven coordinates and POM
runtime dependencies instead of treating bare AAR files as transitive Gradle
artifacts. This repository is a CI input, never a dynamic Android code update.
"""
import argparse
import hashlib
import json
import re
import shutil
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "ci/forge"))
from android_aar_catalog import (
    identity, digest_file, tracked_git_objects, validate_aar, verify as verify_catalog,
)

GROUP = "com.postlain.forge"
PREFIX = GROUP.replace(".", "/")
DECLARATION = re.compile(r'\b(api|implementation|runtimeOnly|compileOnly)\s*\(\s*"([^"]+)"\s*\)')
PROJECT = re.compile(r'\b(api|implementation|runtimeOnly|compileOnly)\s*\(\s*project\(":([^"]+)"\)\s*\)')
JAR_MODULES = {
    "platform-core": "platform/core",
    "platform-experience": "platform/experience",
    "platform-kmp-core": "platform/kmp-core",
}
SHA = re.compile(r"^[0-9a-f]{64}$")


def fingerprint_platform(name, entries, versions):
    prefix = JAR_MODULES[name] + "/"
    selected = sorted((path, obj) for path, obj in entries
                      if path.startswith(prefix) or path in (
                          "kl7-gpu-system-app/build.gradle.kts",
                          "kl7-gpu-system-app/gradle.properties",
                          "kl7-gpu-system-app/settings.gradle.kts",
                      ))
    if not any(path.startswith(prefix) for path, _ in selected):
        raise ValueError("Missing platform tracked inputs: " + name)
    h = hashlib.sha256(("POSTLAIN_BINARY_PLATFORM_V1\0" + name).encode())
    for path, obj in selected:
        h.update(path.encode("utf-8", "surrogateescape") + b"\0")
        h.update(obj.encode("ascii") + b"\0")
    if name != "platform-kmp-core":
        h.update(versions["platform-kmp-core"].encode())
    return h.hexdigest()


def coordinates():
    modules, versions = identity()
    entries = tracked_git_objects()
    platform = {}
    for name in ("platform-kmp-core", "platform-core", "platform-experience"):
        platform[name] = fingerprint_platform(name, entries, platform)
    result = {name: (GROUP, "module-" + name, versions[name], "aar")
              for name in modules}
    result.update({name: (GROUP, name, v, "jar") for name, v in platform.items()})
    return modules, result


def package_location(repo, coord):
    group, artifact, version, packaging = coord
    directory = Path(repo) / group.replace(".", "/") / artifact / version
    return directory / (artifact + "-" + version + "." + packaging)


def dependency_list(name, modules, coords):
    folder = ("kl7-gpu-system-app/modules/" + name if name in modules
              else JAR_MODULES[name])
    script = (ROOT / folder / "build.gradle.kts").read_text(encoding="utf-8")
    deps = []
    for configuration, project in PROJECT.findall(script):
        key = project.split(":")[-1]
        if key not in coords:
            raise ValueError("Unknown project Maven dependency: " + project)
        deps.append((coords[key], configuration))
    for configuration, declaration in DECLARATION.findall(script):
        parts = declaration.split(":")
        if len(parts) != 3 or not all(parts):
            raise ValueError("Unsupported external Maven coordinate: " + declaration)
        deps.append(((parts[0], parts[1], parts[2], "jar"), configuration))
    if name == "platform-kmp-core":
        deps.append((("org.jetbrains.kotlin", "kotlin-stdlib", "2.1.21", "jar"), "api"))
    # Prevent repeated equivalent dependencies caused by the KMP prebuilt/source
    # Gradle conditional. Explicit POM deps are the same in both paths.
    unique = {}
    for coordinate, conf in deps:
        key = coordinate[:3]
        # Preserve compileOnly as Maven provided, never as runtime/compile.
        scope = {"api": "compile", "implementation": "runtime",
                 "runtimeOnly": "runtime", "compileOnly": "provided"}[conf]
        priority = {"provided": 0, "runtime": 1, "compile": 2}
        if key not in unique or priority[scope] > priority[unique[key][1]]:
            unique[key] = (coordinate, scope)
    return [unique[k] for k in sorted(unique)]


def pom_bytes(coord, deps):
    group, artifact, version, packaging = coord
    project = ET.Element("project", {"xmlns": "http://maven.apache.org/POM/4.0.0"})
    for key, value in [
        ("modelVersion", "4.0.0"), ("groupId", group), ("artifactId", artifact),
        ("version", version), ("packaging", packaging),
        ("description", "POSTLAIN FORGE source-closure verified binary"),
    ]:
        ET.SubElement(project, key).text = value
    dependencies = ET.SubElement(project, "dependencies")
    for (dep_group, dep_artifact, dep_version, dep_type), scope in deps:
        dep = ET.SubElement(dependencies, "dependency")
        # Third-party Android AAR packages must resolve their actual Maven
        # POM packaging. Never force external AARs to the .jar extension.
        fields = [
            ("groupId", dep_group), ("artifactId", dep_artifact),
            ("version", dep_version),
        ]
        if dep_group == GROUP:
            fields.append(("type", dep_type))
        fields.append(("scope", scope))
        for key, value in fields:
            ET.SubElement(dep, key).text = value
    return ET.tostring(project, encoding="utf-8", xml_declaration=True) + b"\n"


def select_jar(module):
    path = ROOT / JAR_MODULES[module] / "build/libs"
    jars = sorted(path.glob("*-jvm.jar" if module == "platform-kmp-core" else "*.jar"))
    if len(jars) != 1 or not jars[0].is_file():
        raise ValueError("Expected exactly one compiled platform JAR: " + module)
    return jars[0]


def expected_files(aars, repo):
    modules, coords = coordinates()
    catalog = json.loads((Path(aars) / "manifest.json").read_text(encoding="utf-8"))
    if len(modules) != 14 or "android-host" not in modules or set(modules) != {row["name"] for row in catalog["modules"]}:
        raise ValueError("AAR identity mismatch")
    files = []
    for name in sorted(coords):
        coordinate = coords[name]
        source = ((Path(aars) / "aars" / (name + ".aar"))
                  if name in modules else select_jar(name))
        if not source.is_file() or source.stat().st_size <= 0:
            raise ValueError("Missing artifact: " + name)
        if name in modules:
            validate_aar(source)
        dest = package_location(repo, coordinate)
        pom = dest.with_suffix(".pom")
        files.append((name, coordinate, source, dest, pom,
                      pom_bytes(coordinate, dependency_list(name, modules, coords))))
    return files


def write(aars, repo):
    verify_catalog(aars)
    repo = Path(repo)
    if repo.exists():
        shutil.rmtree(repo)
    repo.mkdir(parents=True)
    files = expected_files(aars, repo)
    rows = []
    props = ["# Generated by POSTLAIN FORGE; immutable source-keyed Maven coordinates"]
    for name, coord, source, dest, pom, xml in files:
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, dest)
        pom.write_bytes(xml)
        rows.append({
            "name": name, "coordinate": ":".join(coord[:3]), "type": coord[3],
            "artifact": dest.relative_to(repo).as_posix(),
            "artifact_sha256": digest_file(dest), "artifact_bytes": dest.stat().st_size,
            "pom": pom.relative_to(repo).as_posix(),
            "pom_sha256": digest_file(pom),
        })
        props.append(("module." if not name.startswith("platform-") else "platform.")
                     + name + "=" + ":".join(coord[:3]))
    coordinate_path = repo / "coordinates.properties"
    coordinate_path.write_text("\n".join(props) + "\n", encoding="utf-8")
    manifest = {
        "schema": 1, "kind": "postlain_forge_binary_maven_repository",
        "cinema": "SUSPENDED", "source_dependency_mode": "binary_maven",
        "coordinates_sha256": digest_file(coordinate_path),
        "artifacts": rows,
    }
    (repo / "manifest.json").write_text(
        json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8"
    )
    verify(repo, aars)
    print("POSTLAIN FORGE binary Maven repo PASS:", len(rows), "artifacts")


def verify(repo, aars):
    repo, aars = Path(repo), Path(aars)
    verify_catalog(aars)
    data = json.loads((repo / "manifest.json").read_text(encoding="utf-8"))
    modules, coords = coordinates()
    rows = data.get("artifacts")
    if (data.get("schema") != 1
            or data.get("kind") != "postlain_forge_binary_maven_repository"
            or data.get("cinema") != "SUSPENDED"
            or data.get("source_dependency_mode") != "binary_maven"
            or not isinstance(rows, list)
            or len(rows) != len(modules) + len(JAR_MODULES)):
        raise ValueError("Invalid binary Maven repository contract")
    actual = {}
    for row in rows:
        name = row.get("name")
        if name not in coords or name in actual:
            raise ValueError("Unknown/duplicate Maven module")
        coord = coords[name]
        path = package_location(repo, coord)
        pom = path.with_suffix(".pom")
        if (row.get("coordinate") != ":".join(coord[:3])
                or row.get("type") != coord[3]
                or row.get("artifact") != path.relative_to(repo).as_posix()
                or row.get("pom") != pom.relative_to(repo).as_posix()
                or not path.is_file() or not pom.is_file()
                or row.get("artifact_bytes") != path.stat().st_size
                or row.get("artifact_sha256") != digest_file(path)
                or row.get("pom_sha256") != digest_file(pom)):
            raise ValueError("Maven artifact or POM mismatch: " + name)
        if pom.read_bytes() != pom_bytes(coord, dependency_list(name, modules, coords)):
            raise ValueError("Unsafe POM dependency mutation: " + name)
        actual[name] = row
    if set(actual) != set(coords) or "cinema" in actual:
        raise ValueError("Missing module or suspended Cinema included")
    # Reject undeclared files in the supposedly immutable repository. Gradle
    # must never resolve an unverified extra artifact or module metadata.
    expected_paths = {"manifest.json", "coordinates.properties"}
    for row in actual.values():
        expected_paths.update((row["artifact"], row["pom"]))
    present_paths = {file.relative_to(repo).as_posix()
                     for file in repo.rglob("*") if file.is_file()}
    if present_paths != expected_paths:
        raise ValueError("Unexpected or missing FORGE Maven repository files")
    props = repo / "coordinates.properties"
    if (not props.is_file()
            or data.get("coordinates_sha256") != digest_file(props)):
        raise ValueError("Maven coordinates file changed")
    lines = [line for line in props.read_text(encoding="utf-8").splitlines()
             if line and not line.startswith("#")]
    expected = {("module." if not name.startswith("platform-") else "platform.")
                + name + "=" + ":".join(coord[:3]) for name, coord in coords.items()}
    if set(lines) != expected or len(lines) != len(expected):
        raise ValueError("Maven coordinates do not match verified identities")
    print("POSTLAIN FORGE binary Maven integrity and POM parity PASS")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=("pack", "verify"))
    parser.add_argument("--aars", required=True)
    parser.add_argument("--repo", required=True)
    args = parser.parse_args()
    if args.action == "pack":
        write(args.aars, args.repo)
    else:
        verify(args.repo, args.aars)


if __name__ == "__main__":
    main()
