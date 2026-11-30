#!/usr/bin/env python3
"""Offline verification of contract-visible Worker routes. No Cloudflare credentials."""
from pathlib import Path
ROOT=Path(__file__).resolve().parent.parent
sources={
  "lingua":("cloudflare/lingua/worker.mjs",("/health","/v1/catalogs","/v1/catalog/"),("LINGUA_SIGNING_KEY","postlain.lingua.v1")),
  "continuum":("services/continuum-worker/src/index.js",("/health","/v1/firmware","/v1/release","/v1/signal"),("FIRMWARE_SIGNING_PKCS8","firmware")),
  "diagnostics":("services/diagnostics-worker/src/index.js",("/health","/v1/enroll","/v1/commands","/v1/result","/v1/report"),("GITHUB_TOKEN","postlain-diag-v1")),
  "cinema":("services/youtube-worker/src/index.js",("/health","/v1/youtube/search"),("YOUTUBE_API_KEY",)),
}
for service,(path,routes,markers) in sources.items():
    code=(ROOT/path).read_text().replace(chr(92)+"/","/")
    for route in routes:
        assert route in code, f"{service} route missing: {route}"
    for marker in markers:
        assert marker in code, f"{service} protocol/binding missing: {marker}"
core=(ROOT/"platform/core/src/main/java/com/postlain/platform/CloudBoundary.java").read_text()
assert "requireTrustedHttps" in core
assert "requireSignedData" in core
assert "requiresPlatformInstaller" in core
print("CLOUDFLARE SERVICE PROTOCOL SURFACE (SOURCE-LEVEL): PASS (4 services)")
print("NOTE: This is NOT a live Worker health/signature test or secret inspection.")
