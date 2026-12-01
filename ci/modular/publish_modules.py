#!/usr/bin/env python3
"""Publish immutable, validated modules using short-lived GitHub Actions OIDC."""
import hashlib
import json
import os
import pathlib
import urllib.request
import urllib.error


BASE = "https://postlain-continuum.postlain-music.workers.dev/v3/android/developer/modules/"


def jwt():
    auth = os.environ["ACTIONS_ID_TOKEN_REQUEST_TOKEN"]
    endpoint = os.environ["ACTIONS_ID_TOKEN_REQUEST_URL"]
    req = urllib.request.Request(
        endpoint + "&audience=postlain-continuum-android-publish-v1",
        headers={"Authorization": "Bearer " + auth, "User-Agent": "POSTLAIN-CI"},
    )
    with urllib.request.urlopen(req, timeout=30) as response:
        return json.load(response)["value"]


def send(path, method, token, payload, digest=None):
    headers = {"Authorization": "Bearer " + token,
               "User-Agent": "POSTLAIN-CI",
               "Content-Type": "application/octet-stream"}
    if digest:
        headers["X-SHA256"] = digest
    request = urllib.request.Request(BASE + path, data=payload,
                                   headers=headers, method=method)
    with urllib.request.urlopen(request, timeout=180) as response:
        if response.status != 200:
            raise RuntimeError(f"Publication failed: {path} HTTP {response.status}")
        return response.read().decode()


def main():
    import sys
    root = pathlib.Path(sys.argv[1])
    manifest_paths = sorted(root.glob("*.json"))
    if not manifest_paths:
        raise RuntimeError("No modules to publish")
    modules = []
    for path in manifest_paths:
        module = json.loads(path.read_text(encoding="utf-8"))
        archive = root / (module["id"] + "-" + module["version"] + ".pkg")
        if not archive.is_file():
            raise RuntimeError("Missing module: " + str(archive))
        body = archive.read_bytes()
        sha = hashlib.sha256(body).hexdigest()
        if sha != module["sha256"] or len(body) != module["size"]:
            raise RuntimeError("Module SHA-256 or length mismatch: " + str(archive))
        modules.append(module)
        print("VERIFIED", module["id"], module["version"], sha)
    for module in modules:
        file = root / (module["id"] + "-" + module["version"] + ".pkg")
        body = file.read_bytes()
        send(module["id"] + "/" + module["version"] + ".pkg",
             "PUT", jwt(), body, module["sha256"])
    result = send("publish", "PUT", jwt(),
                  json.dumps({"modules": modules}, separators=(",", ":")).encode())
    print("CONTINUUM MODULE PUBLICATION:", result)
    request = urllib.request.Request(BASE + "manifest", headers={
        "User-Agent": "POSTLAIN-Console/Modules",
        "Accept": "application/json",
        "Cache-Control": "no-cache",
    })
    try:
        with urllib.request.urlopen(request, timeout=30) as envelope:
            published = json.load(envelope)
    except urllib.error.HTTPError as error:
        print("Module manifest HTTP", error.code, error.read(512).decode("utf-8", "replace"))
        raise
    if published.get("purpose") != "postlain-modules-v1":
        raise RuntimeError("Published manifest not signed")
    print("SIGNED MANIFEST PRESENT")


if __name__ == "__main__":
    main()
