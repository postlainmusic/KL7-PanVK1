#!/usr/bin/env python3
"""Verify actual Kotlin OTA trust boundary, not retired Java implementation."""
from pathlib import Path
import re

base = Path("kl7-gpu-system-app/modules/updater/src/main/java/com/postlain/kl7gpusystem")
updater = (base / "PostlainUpdater.kt").read_text(encoding="utf-8")
transfer = (base / "PostlainDownloadSession.kt").read_text(encoding="utf-8")
continuum = Path("services/continuum-worker/src/index.js").read_text(encoding="utf-8")

checks = (
    (updater, 'https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/'),
    (updater, 'link.startsWith(CLOUDFLARE_APK)'),
    (updater, 'verifySignedApk(a,result,latest)'),
    (transfer, 'private const val CLOUDFLARE_HOST = "postlain-continuum.postlain-music.workers.dev"'),
    (transfer, 'url.protocol.equals("https", true)'),
    (transfer, 'url.userInfo != null'),
    (transfer, 'url.port != -1 && url.port != 443'),
    (transfer, 'cloudflarePath.matcher(url.path).matches()'),
    (transfer, 'url.query == null && url.ref == null'),
    (transfer, 'if (!trusted(url)) throw SecurityException("Unsafe release host")'),
    (transfer, 'connection.instanceFollowRedirects = false'),
    (transfer, 'expected == checksum(part)'),
    (transfer, 'MessageDigest.getInstance("SHA-256")'),
    (transfer, 'MAX_APK'),
    (continuum, 'const ANDROID_PUBLIC="https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/"'),
)
for source, token in checks:
    assert token in source, "OTA Kotlin trust contract missing: " + token
assert re.search(r'const ANDROID_FILES=.{0,100}POSTLAIN-Console', continuum)
assert re.search(r'cloudflarePath\s*=\s*Pattern\.compile\("\^/v2/android/developer/', transfer)
assert 'REASON_CRASH_NATIVE' not in transfer
print("POSTLAIN OTA Kotlin: HTTPS host/path/redirect, SHA-256 and signed APK boundary PASS")
