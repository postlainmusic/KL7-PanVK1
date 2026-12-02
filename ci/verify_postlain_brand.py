#!/usr/bin/env python3
"""Fail closed when POSTLAIN's approved app icon is missing, swapped or bypassed."""
import hashlib
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
MASTER = ROOT / "appicon/appicon.png"
PACKAGED = ROOT / "kl7-gpu-system-app/app/src/main/res/drawable-nodpi/postlain_master.png"
MANIFEST = ROOT / "kl7-gpu-system-app/app/src/main/AndroidManifest.xml"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def verify(require_staged=False):
    if not MASTER.is_file() or MASTER.is_symlink():
        raise ValueError("Approved POSTLAIN master app icon is missing or unsafe")
    if MASTER.read_bytes()[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("Approved POSTLAIN app icon is not PNG")
    manifest = ET.parse(MANIFEST).getroot()
    app = manifest.find("application")
    if app is None or app.get(ANDROID + "icon") != "@drawable/postlain_master":
        raise ValueError("AndroidManifest must reference approved @drawable/postlain_master")
    if not require_staged:
        return
    if not PACKAGED.is_file() or PACKAGED.is_symlink():
        raise ValueError("APK staged icon missing")
    if hashlib.sha256(MASTER.read_bytes()).digest() != hashlib.sha256(PACKAGED.read_bytes()).digest():
        raise ValueError("APK staged icon does not match the user-approved master")


if __name__ == "__main__":
    try:
        verify("--staged" in sys.argv[1:])
    except (OSError, ValueError, ET.ParseError) as exc:
        print("POSTLAIN_BRAND_CONTRACT_FAIL:", exc, file=sys.stderr)
        sys.exit(1)
    print("POSTLAIN_BRAND_CONTRACT_PASS")
