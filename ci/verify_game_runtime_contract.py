#!/usr/bin/env python3
from pathlib import Path
base = Path("kl7-gpu-system-app")
catalog = (base / "modules/library/src/main/java/com/postlain/kl7gpusystem/RuntimeGameCatalog.java").read_text()
library = (base / "modules/library/src/main/java/com/postlain/kl7gpusystem/LibraryScreen.java").read_text()
activity = (base / "app/src/main/java/com/postlain/kl7gpusystem/MainActivity.java").read_text()
gradle = (base / "modules/library/build.gradle.kts").read_text()
assert "ACTION_OPEN_DOCUMENT_TREE" in catalog
assert "takePersistableUriPermission" in catalog
assert "getPersistedUriPermissions" in catalog
assert "ENGINE REQUIRED" in catalog
assert "new Thread(" in catalog and "runOnUiThread" in catalog
assert "MAX_DEPTH=4" in catalog
assert "MAX_DIRECTORIES=1200" in catalog
assert "PostlainStorage.publicPath()" in catalog
assert "recognize(folder,files,dirs)" in catalog
assert "manifest.containsKey(\"common.rpf\")" in catalog
assert "manifest.containsKey(\"androida.rpf\")" in catalog
assert "gameFolder" in catalog
assert "GTA_V_NATIVE_DATA" in catalog
assert "saved.add(uri.toString())" in catalog
assert "DexClassLoader" not in catalog
assert "System.load(" not in catalog
assert "RuntimeGameCatalog.choose(host)" in library
assert "RuntimeGameCatalog.mount(host,grid,cellW,cardH,geometry.gap)" in library
assert "RuntimeGameCatalog.onFolderResult(this,requestCode,resultCode,data)" in activity
assert 'androidx.documentfile:documentfile:1.1.0' in gradle
print("POSTLAIN folder game import and safe unsupported-engine gate: PASS")
