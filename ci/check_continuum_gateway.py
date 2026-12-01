#!/usr/bin/env python3
"""POSTLAIN CONTINUUM public gateway smoke + actual ECDSA signature verification.
Runs on GitHub Actions AFTER release deployment. Never accesses signing private key.
"""
import base64
import json
import re
import subprocess
import tempfile
import urllib.request
from pathlib import Path

BASE = "https://postlain-continuum.postlain-music.workers.dev"
KEY_B64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEaSjMIgL4uuSOHreUfmHnNlwm1iz+A0V/upqTc8D3zPEpmldixRa8atSRsJ02jGtlbylARBuxLBybb2wMWuEMdw=="
APK = "https://github.com/postlainmusic/KL7-PanVK1/releases/download/console-dev/POSTLAIN-Console.apk"


def get_json(path):
    req = urllib.request.Request(BASE + path, headers={
        "User-Agent": "POSTLAIN-Continuum-Smoke/1", "Accept": "application/json"
    })
    with urllib.request.urlopen(req, timeout=25) as result:
        body = result.read(16000)
        if result.read(1):
            raise AssertionError(f"oversized response {path}")
        return json.loads(body)


health = get_json("/health")
assert health["service"] == "postlain-continuum"
assert health["firmwareConfigured"] is True
print("CONTINUUM /health: PASS")

release = get_json("/v1/release")
assert isinstance(release["versionCode"], int) and release["versionCode"] >= 1
assert release["apkUrl"] == APK or re.fullmatch(r"https://postlain-continuum\.postlain-music\.workers\.dev/v2/android/developer/\d+/\d+/POSTLAIN-Console\.apk",release["apkUrl"])
assert re.fullmatch("[a-f0-9]{64}", release["sha256"])
print("CONTINUUM /v1/release: PASS", release["versionCode"])

signal = get_json("/v1/signal")
assert signal["versionCode"] == release["versionCode"] or signal["versionCode"] >= 1
print("CONTINUUM /v1/signal: PASS")

firmware = get_json("/v1/firmware")
assert firmware["schema"] == 1 and firmware["algorithm"] == "ES256"
payload = base64.b64decode(firmware["payload"], validate=True)
signature = base64.b64decode(firmware["signature"], validate=True)
config = json.loads(payload)
assert config["schema"] == 1
assert config["channel"] == "developer"
assert config["apply"] == "on_idle"
assert isinstance(config["generation"], int) and config["generation"] >= 1
assert isinstance(config["animation_enabled"], bool)

with tempfile.TemporaryDirectory() as directory:
    root = Path(directory)
    (root / "pub.der").write_bytes(base64.b64decode(KEY_B64))
    (root / "data").write_bytes(payload)
    (root / "signature.der").write_bytes(signature)
    subprocess.run([
        "openssl", "pkey", "-pubin", "-inform", "DER", "-in", str(root / "pub.der"),
        "-out", str(root / "pub.pem")
    ], check=True, capture_output=True)
    result = subprocess.run([
        "openssl", "dgst", "-sha256", "-verify", str(root / "pub.pem"),
        "-signature", str(root / "signature.der"), str(root / "data")
    ], check=True, capture_output=True, text=True)
    assert "Verified OK" in result.stdout

print("CONTINUUM signed firmware: PASS", "generation", config["generation"])
