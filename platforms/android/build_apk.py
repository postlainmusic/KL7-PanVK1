#!/usr/bin/env python3
"""Build the real Android developer APK when the local Android toolchain exists.

No network bootstrap, CI trigger, fake APK, permission escalation or secret upload.
Use --check to inspect prerequisites; normal invocation runs Gradle assembleDebug,
then validates the generated ZIP contents and outputs a SHA-256 digest.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import zipfile

ANDROID_DIR = Path(__file__).resolve().parent
REPO_DIR = ANDROID_DIR.parent.parent
APK = ANDROID_DIR / "app/build/outputs/apk/debug/app-debug.apk"


def locate_gradle(directory: Path, which=shutil.which) -> list[str] | None:
    wrapper = directory / ("gradlew.bat" if os.name == "nt" else "gradlew")
    if wrapper.is_file():
        return [str(wrapper)] if os.name == "nt" else ["sh", str(wrapper)]
    installed = which("gradle")
    return [installed] if installed else None


def locate_sdk(environ=os.environ, directory: Path = ANDROID_DIR) -> Path | None:
    value = environ.get("ANDROID_HOME") or environ.get("ANDROID_SDK_ROOT")
    if not value:
        settings = directory / "local.properties"
        if settings.is_file():
            for line in settings.read_text(encoding="utf-8").splitlines():
                if line.strip().startswith("sdk.dir="):
                    value = line.split("=", 1)[1].strip()
                    break
    return Path(value).expanduser() if value else None


def inspect(directory: Path = ANDROID_DIR, repo: Path = REPO_DIR,
            environ=os.environ, which=shutil.which) -> dict:
    problems: list[str] = []
    sdk = locate_sdk(environ, directory)
    if not which("java") or not which("javac"):
        problems.append("JDK required (Java 17+; java and javac must be on PATH)")
    gradle = locate_gradle(directory, which)
    if not gradle:
        problems.append("Gradle 8.9 required: install Gradle or add a verified wrapper")
    if sdk is None:
        problems.append("ANDROID_HOME/ANDROID_SDK_ROOT not set")
    elif not sdk.is_dir():
        problems.append("Android SDK directory does not exist")
    else:
        if not (sdk / "platforms/android-35/android.jar").is_file():
            problems.append("Android SDK Platform 35 (android.jar) missing")
        if not any((sdk / "build-tools").glob("*/aapt2*")):
            problems.append("Android SDK build-tools with aapt2 missing")
        if not any((sdk / "ndk").glob("*/build/cmake/android.toolchain.cmake")):
            problems.append("Android NDK side-by-side toolchain missing")
        if not any((sdk / "cmake").glob("*/bin/cmake*")) and not which("cmake"):
            problems.append("CMake missing (install Android SDK CMake or local CMake)")
    if not (repo / "assets/branding/appicon.png").is_file():
        problems.append("Original POSTLAIN icon missing: assets/branding/appicon.png")
    for relative in ("settings.gradle.kts", "app/build.gradle.kts",
                     "app/src/main/AndroidManifest.xml",
                     "app/src/main/java/com/postlain/launcher/MainActivity.kt",
                     "adapters/jni.cpp", "adapters/gles2_backend.cpp"):
        if not (directory / relative).is_file():
            problems.append(f"Required Android source missing: {relative}")
    if not (repo / "CMakeLists.txt").is_file():
        problems.append("Root native CMakeLists.txt missing")
    return {"ready": not problems, "gradle": gradle, "sdk": str(sdk) if sdk else None,
            "problems": problems}


def validate_apk(path: Path) -> dict:
    if not path.is_file():
        raise ValueError(f"APK not generated: {path}")
    try:
        with zipfile.ZipFile(path) as archive:
            names = set(archive.namelist())
            required = ["AndroidManifest.xml", "classes.dex", "lib/arm64-v8a/libpostlain_android.so"]
            missing = [name for name in required if name not in names]
            # Android AAPT2 compiles resource names; check the original at preflight
            # and ensure at least one packaged PNG resource survives compression.
            if not any(name.startswith("res/") and name.endswith(".png") for name in names):
                missing.append("packaged res/*.png")
            if missing:
                raise ValueError("APK missing required entries: " + ", ".join(missing))
    except zipfile.BadZipFile as exc:
        raise ValueError("Invalid ZIP/APK output") from exc
    sha = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            sha.update(chunk)
    return {"apk": str(path), "bytes": path.stat().st_size, "sha256": sha.hexdigest()}


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="preflight only; do not start a build")
    parser.add_argument("--json", action="store_true", help="machine-readable result")
    args = parser.parse_args(argv)
    report = inspect()
    if report["ready"] and not args.check:
        # Never validate an old successful APK after a new failed build.
        APK.unlink(missing_ok=True)
        result = subprocess.run(report["gradle"] + [":app:assembleDebug", "--stacktrace"],
                                cwd=ANDROID_DIR, check=False)
        report["gradle_exit_code"] = result.returncode
        if result.returncode:
            report["problems"].append("Gradle assembleDebug failed; inspect actual stderr above")
        else:
            try:
                report["artifact"] = validate_apk(APK)
            except ValueError as exc:
                report["problems"].append(str(exc))
    report["ready"] = not report["problems"]
    if args.json:
        print(json.dumps(report, indent=2, ensure_ascii=False))
    else:
        print("Android preflight: " + ("READY" if report["ready"] else "BLOCKED"))
        for issue in report["problems"]:
            print(" - " + issue)
        if "artifact" in report:
            print("Verified APK: " + str(report["artifact"]))
    return 0 if report["ready"] else 2


if __name__ == "__main__":
    sys.exit(main())
