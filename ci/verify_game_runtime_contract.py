#!/usr/bin/env python3
from pathlib import Path
import subprocess
import tempfile

base=Path("kl7-gpu-system-app")
prefix=base/"modules/library/src/main/java/com/postlain/kl7gpusystem"
catalog=(prefix/"RuntimeGameCatalog.java").read_text()
signature=(prefix/"GameFolderSignature.java").read_text()
library=(prefix/"LibraryScreen.java").read_text()
activity=(base/"app/src/main/java/com/postlain/kl7gpusystem/MainActivity.java").read_text()
gradle=(base/"modules/library/build.gradle.kts").read_text()
assert "ACTION_OPEN_DOCUMENT_TREE" in catalog
assert "takePersistableUriPermission" in catalog
assert "getPersistedUriPermissions" in catalog
assert "PostlainStorage.publicPath()" in catalog
assert 'new java.io.File(PostlainStorage.publicPath(),"Games")' in catalog
assert "MAX_DEPTH=4" in catalog and "MAX_DIRECTORIES=1200" in catalog
assert "GameFolderSignature.detect(" in catalog
assert "DocumentFile.fromTreeUri" in catalog and "DocumentFile.fromFile" in catalog
assert 'new Thread(' in catalog and "runOnUiThread" in catalog
assert "WINDOWS RUNTIME REQUIRED" in signature
assert "ENGINE REQUIRED" in signature
assert "DexClassLoader" not in catalog and "System.load(" not in catalog
assert "RuntimeGameCatalog.choose(host)" in library
assert "RuntimeGameCatalog.mount(host,grid,cellW,cardH,geometry.gap)" in library
assert "RuntimeGameCatalog.mount(host,page)" not in library
assert "RuntimeGameCatalog.onFolderResult(this,requestCode,resultCode,data)" in activity
assert 'androidx.documentfile:documentfile:1.1.0' in gradle
with tempfile.TemporaryDirectory(prefix="postlain-game-signatures-") as temp:
    subprocess.run(["javac","-d",temp,str(prefix/"GameFolderSignature.java"),
                    "ci/GameFolderSignatureTest.java"],check=True)
    subprocess.run(["java","-cp",temp,
                    "com.postlain.kl7gpusystem.GameFolderSignatureTest"],check=True)
print("POSTLAIN smart folder discovery and unified Library contract: PASS")
