"""Record the native payload actually distributed in this APK for license review."""
import hashlib
import json
from pathlib import Path
import sys
import zipfile

apk = Path(sys.argv[1])
with zipfile.ZipFile(apk) as package:
    entries = []
    for item in sorted(package.infolist(), key=lambda entry: entry.filename):
        if item.filename.startswith("lib/") and item.filename.endswith(".so"):
            with package.open(item) as binary:
                digest = hashlib.file_digest(binary, "sha256").hexdigest()
            entries.append(dict(path=item.filename, size=item.file_size, sha256=digest))
if not entries:
    raise ValueError("Missing native libraries")
with apk.open("rb") as binary:
    artifact = hashlib.file_digest(binary, "sha256").hexdigest()
apk.with_name("native-inventory.json").write_text(
    json.dumps(dict(apkSha256=artifact, libraries=entries), indent=2) + "\n", encoding="utf-8")
