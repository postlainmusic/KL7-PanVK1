#!/usr/bin/env python3
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import zipfile


def readelf(*args):
    return subprocess.check_output(["readelf", "-W", *args], text=True)


def validate(driver):
    header = readelf("-h", str(driver))
    if not re.search(r"Machine:\s+AArch64\b", header):
        raise RuntimeError("Driver must target Android ARM64 (AArch64)")

    dynamic = readelf("-d", str(driver))
    needed = re.findall(r"\(NEEDED\).*?\[(.*?)\]", dynamic)
    if any("libdrm" in library.lower() for library in needed):
        raise RuntimeError("Driver still depends on an external libdrm: " + str(needed))
    if "liblog.so" not in needed:
        raise RuntimeError("Android Logcat diagnostics require liblog.so: " + str(needed))

    symbols = readelf("--dyn-syms", str(driver))
    unresolved = [
        line for line in symbols.splitlines()
        if re.search(r"\bUND\b", line)
        and re.search(r"\bdrm[A-Z][A-Za-z0-9_]*\b", line)
    ]
    if unresolved:
        raise RuntimeError("Unresolved LibDRM symbols:\n" + "\n".join(unresolved))
    if "drmCloseBufferHandle" in symbols and any(
        "UND" in line for line in symbols.splitlines()
        if "drmCloseBufferHandle" in line
    ):
        raise RuntimeError("drmCloseBufferHandle remains unresolved")
    print("PASS: AArch64 driver, no libdrm NEEDED, no undefined LibDRM calls")
    print("Dynamic dependencies:", ", ".join(needed))


def write_zip(target, entries):
    with zipfile.ZipFile(target, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as archive:
        for source, destination in entries:
            archive.write(source, destination)
    with zipfile.ZipFile(target) as archive:
        bad = archive.testzip()
        if bad:
            raise RuntimeError("ZIP integrity failure: " + bad)
    digest = hashlib.sha256(target.read_bytes()).hexdigest()
    target.with_name(target.name + ".sha256").write_text(
        f"{digest}  {target.name}\n", encoding="utf-8"
    )
    print(f"PASS: {target} ({digest})")


def main():
    if len(sys.argv) != 3:
        raise SystemExit("Usage: package_driver.py DRIVER_STAGE DIST_DIR")
    stage, dist = (pathlib.Path(arg) for arg in sys.argv[1:])
    driver = stage / "lib64/libvulkan_panfrost.so"
    if not driver.is_file():
        raise RuntimeError("Missing built Vulkan library: " + str(driver))
    validate(driver)
    dist.mkdir(parents=True, exist_ok=True)
    readme = stage / "README.txt"
    manifest = stage / "share/vulkan/icd.d/panfrost_icd.armv8.json"
    for required in (readme, manifest):
        if not required.is_file():
            raise RuntimeError("Missing package asset: " + str(required))
    metadata = {
        "schemaVersion": 1,
        "name": "KL7 PanVK Mali-G57 MC2",
        "description": "Experimental PanVK for TECNO KL7 with Android WSI diagnostics",
        "author": "POSTLAIN",
        "packageVersion": "0.7.2-dev",
        "vendor": "Mesa",
        "driverVersion": "Mesa 26.3.0-devel",
        "minApi": 34,
        "libraryName": driver.name,
    }
    metadata_path = dist / "meta.json"
    metadata_path.write_text(json.dumps(metadata, indent=2) + "\n", encoding="utf-8")
    write_zip(dist / "kl7-panvk-launcher.zip", [
        (driver, driver.name),
        (readme, "README.txt"),
        (metadata_path, "meta.json"),
    ])
    with zipfile.ZipFile(dist / "kl7-panvk-launcher.zip") as package:
        embedded = json.loads(package.read("meta.json"))
        if embedded["libraryName"] not in package.namelist():
            raise RuntimeError("AdrenoTools driver filename missing from ZIP")
        if embedded["schemaVersion"] != 1:
            raise RuntimeError("Invalid AdrenoTools schema")
    print("PASS: AdrenoTools manifest and shared library verified")
    write_zip(dist / "kl7-panvk-android-arm64.zip", [
        (driver, "kl7-panvk-android-arm64/lib64/" + driver.name),
        (manifest, "kl7-panvk-android-arm64/share/vulkan/icd.d/" + manifest.name),
        (readme, "kl7-panvk-android-arm64/README.txt"),
    ])


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, subprocess.CalledProcessError) as exc:
        print("FAIL:", exc, file=sys.stderr)
        raise SystemExit(1) from exc
