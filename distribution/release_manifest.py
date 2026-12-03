#!/usr/bin/env python3
"""Deterministic developer-release manifest. No network, upload or signing."""
import argparse
import hashlib
import json
from pathlib import Path
import re

NAME = "postlain-android-dev-arm64.apk"
COMMIT = re.compile(r"^[0-9a-f]{40}$")
TAG = re.compile(r"^postlain-dev-[0-9a-f]{12}$")


def digest(path):
    size = 0
    value = hashlib.sha256()
    with Path(path).open("rb") as source:
        for data in iter(lambda: source.read(1024 * 1024), b""):
            value.update(data)
            size += len(data)
    return value.hexdigest(), size


def create(apk, source_commit, tag):
    apk = Path(apk)
    if not COMMIT.fullmatch(source_commit) or not TAG.fullmatch(tag) or tag != "postlain-dev-" + source_commit[:12]:
        raise ValueError("Developer tag must match the full source commit")
    if apk.name != NAME:
        raise ValueError("Unexpected APK filename")
    sha, size = digest(apk)
    if size < 1024:
        raise ValueError("APK cannot be empty or trivially small")
    return {
        "schema": 1,
        "platform": "android",
        "abi": "arm64-v8a",
        "channel": "preview",
        "signing": "debug",
        "device_validated": False,
        "app_id": "com.postlain.launcher.dev",
        "source_commit": source_commit,
        "tag": tag,
        "filename": NAME,
        "size_bytes": size,
        "sha256": sha
    }


def verify(apk, document):
    if not isinstance(document, dict) or set(document) != set(create(apk, document.get("source_commit", ""), document.get("tag", ""))):
        raise ValueError("Manifest schema mismatch")
    if document != create(apk, document["source_commit"], document["tag"]):
        raise ValueError("Release manifest does not match APK bytes or approved preview metadata")
    return True


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("operation", choices=("create", "verify"))
    parser.add_argument("--apk", required=True)
    parser.add_argument("--commit")
    parser.add_argument("--tag")
    parser.add_argument("--output")
    parser.add_argument("--manifest")
    args = parser.parse_args()
    if args.operation == "create":
        if not (args.commit and args.tag and args.output):
            parser.error("create requires --commit --tag --output")
        document = create(args.apk, args.commit, args.tag)
        Path(args.output).write_text(json.dumps(document, sort_keys=True, indent=2) + "\n", encoding="utf-8")
        print("Manifest written:", args.output, document["sha256"])
    else:
        if not args.manifest:
            parser.error("verify requires --manifest")
        document = json.loads(Path(args.manifest).read_text(encoding="utf-8"))
        verify(args.apk, document)
        print("Verified developer preview manifest:", document["sha256"])


if __name__ == "__main__":
    main()
