#!/usr/bin/env python3
"""Guard the POSTLAIN OTA URL trust boundary used by the Android downloader."""
from pathlib import Path
import re

updater=Path("kl7-gpu-system-app/modules/updater/src/main/java/com/postlain/kl7gpusystem/PostlainUpdater.java").read_text()
transfer=Path("kl7-gpu-system-app/modules/updater/src/main/java/com/postlain/kl7gpusystem/PostlainDownloadSession.java").read_text()
continuum=Path("services/continuum-worker/src/index.js").read_text()

assert 'CLOUDFLARE_APK="https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/"' in updater
assert 'host.equals(CLOUDFLARE_HOST)' in transfer
assert 'CLOUDFLARE_PATH.matcher(url.getPath()).matches()' in transfer
assert 'url.getQuery()==null&&url.getRef()==null' in transfer
assert '(url.getPort()!=-1&&url.getPort()!=443)' in transfer
assert 'if(!trusted(url))throw new SecurityException("Unsafe release host")' in transfer
assert 'expected.equals(checksum(part))' in transfer
assert 'verifySignedApk(a,result,latest);' in updater
assert 'ANDROID_PUBLIC="https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/"' in continuum
assert re.search(r'const ANDROID_FILES=.{0,100}POSTLAIN-Console',continuum)
print("POSTLAIN OTA: exact HTTPS host/path allowlist, SHA-256 and APK signature contracts PASS")
