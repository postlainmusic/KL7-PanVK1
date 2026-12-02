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
STYLES = ROOT / "kl7-gpu-system-app/app/src/main/res/values/styles.xml"
BOOT = ROOT / "kl7-gpu-system-app/modules/boot/src/main/java/com/postlain/kl7gpusystem/WelcomeExperience.kt"
LEGACY_ICON = ROOT / "kl7-gpu-system-app/app/src/main/res/drawable/ic_postlain_launcher.xml"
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
    # Lock both Android system splash and POSTLAIN's in-app welcome to one master.
    styles = ET.parse(STYLES).getroot()
    theme = next((s for s in styles.findall("style") if s.get("name") == "AppTheme"), None)
    if theme is None:
        raise ValueError("POSTLAIN AppTheme missing")
    items = {item.get("name"): (item.text or "").strip() for item in theme.findall("item")}
    if items.get("android:windowSplashScreenAnimatedIcon") != "@drawable/postlain_master":
        raise ValueError("Android splash must use approved @drawable/postlain_master")
    for key in ("android:windowSplashScreenBackground",
                "android:windowSplashScreenIconBackgroundColor"):
        if items.get(key, "").lower() != "#ffffff":
            raise ValueError(f"{key} must preserve the approved white Android splash background")
    boot = BOOT.read_text(encoding="utf-8")
    if ('setImageResource(activity.resources.getIdentifier("postlain_master"' not in boot
            or 'val splash = FrameLayout(activity).apply { setBackgroundColor(0xff02050c.toInt()) }' not in boot
            or "setBackgroundColor(Color.WHITE)" in boot):
        raise ValueError("In-app welcome must use approved master and dark splash")
    if LEGACY_ICON.exists():
        raise ValueError("Unapproved blue/purple splash icon remains in Android resources")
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
