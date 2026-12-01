#!/usr/bin/env python3
"""Deterministic, non-privileged package builder for POSTLAIN signed distribution."""
import argparse
import hashlib
import json
import pathlib
import re
import zipfile


def package(module_id, version, kind, source, destination, changelog, source_fingerprint=None):
    if not re.fullmatch(r"[a-z][a-z0-9-]{2,63}", module_id):
        raise ValueError("invalid module id")
    if not re.fullmatch(r"[0-9]{1,7}\.[0-9]{1,7}\.[0-9]{1,7}(?:-[a-z0-9.-]{1,24})?", version):
        raise ValueError("invalid module version")
    if source_fingerprint is not None and not re.fullmatch(r"[0-9a-f]{64}", source_fingerprint):
        raise ValueError("invalid source fingerprint")
    if kind not in ("driver", "data", "runtime", "assets"):
        raise ValueError("invalid module kind")
    source = pathlib.Path(source)
    if not source.is_file() or source.stat().st_size < 1:
        raise ValueError("payload missing")
    if source.stat().st_size > 110 * 1024 * 1024:
        raise ValueError("payload too large")
    if kind == "driver" and source.name != "libvulkan_panfrost.so":
        raise ValueError("unexpected driver payload")
    archive_name = "payload/libvulkan_panfrost.so" if kind == "driver" else "payload/data.json"
    raw = source.read_bytes()
    if kind != "driver":
        json.loads(raw)
    hardware = None
    if module_id == "panvk-kl7":
        if kind != "driver":
            raise ValueError("PanVK requires driver package")
        hardware = {"profile": "tecno-kl7-mali-g57-mc2-v1", "manufacturer": "TECNO",
                    "device": "KL7", "gpu": "Mali-G57 MC2", "gpuId": "0x90930010",
                    "architecture": "Valhall", "kernelInterface": "Mali JM",
                    "uapiReference": "r54p1", "qualification": "unverified"}
    meta = {
        "schema": 1, "id": module_id, "version": version, "kind": kind,
        "payload": archive_name, "payloadSha256": hashlib.sha256(raw).hexdigest(),
        "payloadBytes": len(raw), "platform": "android", "abi": "arm64-v8a",
        "minSdk": 34, "activation": "restart" if kind in ("driver", "runtime") else "hot",
    }
    if source_fingerprint:
        meta["sourceFingerprint"] = source_fingerprint
    if hardware:
        meta["hardware"] = hardware
    destination = pathlib.Path(destination)
    destination.mkdir(parents=True, exist_ok=True)
    result = destination / f"{module_id}-{version}.pkg"
    with zipfile.ZipFile(result, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as archive:
        for name, body in (
            ("module.json", (json.dumps(meta, sort_keys=True, separators=(",", ":")) + "\n").encode()),
            (archive_name, raw),
        ):
            info = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o100644 << 16
            archive.writestr(info, body, compress_type=zipfile.ZIP_DEFLATED, compresslevel=6)
    with zipfile.ZipFile(result) as check:
        assert check.testzip() is None
        assert check.namelist() == ["module.json", archive_name]
        assert hashlib.sha256(check.read(archive_name)).hexdigest() == meta["payloadSha256"]
    sha = hashlib.sha256(result.read_bytes()).hexdigest()
    release = {
        "id": module_id, "version": version, "sha256": sha,
        "size": result.stat().st_size, "activation": meta["activation"],
        "kind": kind, "abi": "arm64-v8a", "minSdk": 34,
        "changelog": changelog[:500],
    }
    if source_fingerprint:
        release["sourceFingerprint"] = source_fingerprint
    if hardware:
        release["hardware"] = hardware
    (destination / f"{module_id}-{version}.json").write_text(
        json.dumps(release, sort_keys=True, indent=2) + "\n", encoding="utf-8"
    )
    print(f"PACKAGED {result} sha256={sha}")
    return result, release


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--id", required=True)
    parser.add_argument("--version", required=True)
    parser.add_argument("--kind", required=True)
    parser.add_argument("--file", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--changelog", required=True)
    parser.add_argument("--source-fingerprint")
    args = parser.parse_args()
    package(args.id, args.version, args.kind, args.file, args.output, args.changelog,
            args.source_fingerprint)
