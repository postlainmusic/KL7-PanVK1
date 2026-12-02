#!/usr/bin/env python3
"""Kotlin-era Game Runtime contract. Source and manifest gates, not gameplay proof."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
PKG = ROOT / "kl7-gpu-system-app"
LIB = PKG / "modules/library/src/main/java/com/postlain/kl7gpusystem"
APP = PKG / "app/src/main/java/com/postlain/kl7gpusystem"
ANDROID = "{http://schemas.android.com/apk/res/android}"

def kotlin_source(name, directory=LIB):
    file = directory / (name + ".kt")
    if not file.is_file():
        raise AssertionError(f"Missing Kotlin runtime implementation: {file.relative_to(ROOT)}")
    return file.read_text(encoding="utf-8")

class KotlinGameRuntimeContract(unittest.TestCase):
    def test_kotlin_sources_owned_and_no_legacy_java(self):
        for name in ("RuntimeGameCatalog", "RuntimeGameHub", "GameFolderSignature",
                     "GameRuntimeBridge", "RuntimeEngineProtocol", "RuntimeDriverQualification",
                     "RuntimePersonalImporter", "RuntimeSessionState", "RuntimeHostFolderAccess",
                     "RuntimeSettingsStore", "GameDataPreflight"):
            self.assertTrue((LIB / (name+".kt")).is_file(), name)
            self.assertFalse((LIB / (name+".java")).exists(), name)

    def test_folder_picker_and_bounded_discovery(self):
        src = kotlin_source("RuntimeGameCatalog")
        for name in ("Intent.ACTION_OPEN_DOCUMENT_TREE", "Intent.FLAG_GRANT_READ_URI_PERMISSION",
                     "Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION", "takePersistableUriPermission",
                     "getPersistedUriPermissions", "DocumentFile.fromTreeUri",
                     "MAX_DEPTH: Int = 4", "MAX_DIRECTORIES: Int = 1200",
                     "MAX_CHILDREN: Int = 2048", "if(code!=REQUEST_FOLDER)return false",
                     "GameFolderSignature.detect(", "GameRuntimeBridge.find("):
            with self.subTest(contract=name):
                self.assertIn(name, src)
        self.assertIn('java.io.File(PostlainStorage.publicPath(),"Games")', src)
        self.assertNotIn("DexClassLoader(", src)
        self.assertNotIn("System.load(", src)

    def test_external_handoff_revalidates_engine_and_uses_saf(self):
        bridge = kotlin_source("GameRuntimeBridge")
        for name in ("RuntimeEngineProtocol.shareableScheme(", "pm.queryIntentActivities(",
                     "PackageManager.MATCH_DEFAULT_ONLY", "PackageManager.GET_META_DATA",
                     "activity.exported", "RuntimeEngineProtocol.supports(",
                     "for (current in find(host,type,folder))",
                     "setClipData(ClipData.newUri(", "Intent.FLAG_GRANT_READ_URI_PERMISSION",
                     "RuntimeSessionJournal.create(", "RuntimeSessionState.Stage.DISPATCHED",
                     "RuntimeSettingsStore.current(", "RuntimeDriverQualification.select(",
                     "RuntimeSessionJournal.failCurrent("):
            with self.subTest(contract=name):
                self.assertIn(name, bridge)
        self.assertNotIn("DexClassLoader(", bridge)
        self.assertNotIn("System.load(", bridge)

    def test_protocol_delegates_to_portable_validation(self):
        source = kotlin_source("RuntimeEngineProtocol")
        portable = (ROOT / "platform/kmp-core/src/commonMain/kotlin/com/postlain/foundation/PortableGameRuntime.kt").read_text()
        for name in ("PortableGameRuntime.gameMime(type)", "PortableGameRuntime.supportsTypes(declaredTypes,gameType)",
                     "PortableGameRuntime.shareableScheme(scheme)", "const val VERSION=1"):
            self.assertIn(name, source)
        for name in ('kind == "GTA_V_NATIVE_DATA"', 'kind == "GTA_V_WINDOWS_DATA"',
                     'scheme.equals("content", ignoreCase=true)', 'declared.split(",")'):
            self.assertIn(name, portable)
        self.assertNotIn('return true', source)

    def test_driver_fallback_requires_evidence(self):
        driver = kotlin_source("RuntimeDriverQualification")
        self.assertIn("PortableDriverQualification.qualifies(", driver)
        self.assertIn("panvk?.qualifies(gpuId,gameBuild,now)==true", driver)
        self.assertIn("Driver.STOCK_ANDROID_VULKAN", driver)
        state = kotlin_source("RuntimeSessionState")
        self.assertIn("PortableGameRuntime.canAdvance(", state)
        self.assertIn("require(canAdvance(from,to))", state)

    def test_private_import_and_game_folder_boundary(self):
        importer = kotlin_source("RuntimePersonalImporter")
        folder = kotlin_source("RuntimeHostFolderAccess")
        for token in ("MAX_APK: Long", "MAX_ENTRY: Long", "SHA-256",
                      "runtime-import", "PostlainLogger.error("):
            self.assertIn(token, importer)
        for token in ("PostlainStorage.hasAllFilesAccess()", "canonicalFile",
                      'File(PostlainStorage.publicPath(),"Games")', "target.isDirectory",
                      "target.path.startsWith(games.path+File.separator)"):
            self.assertIn(token, folder)
        self.assertIn('folder.scheme.equals("content",ignoreCase=true)', folder)
        self.assertIn("RuntimeHostFolderAccess.allowed(gameFolder)", importer)

    def test_native_activity_is_private_and_unverified(self):
        manifest = ET.parse(PKG / "app/src/main/AndroidManifest.xml").getroot()
        app = manifest.find("application")
        self.assertIsNotNone(app)
        activities = [a for a in app.findall("activity")
                      if a.attrib.get(ANDROID+"name") == "com.thegwchr.fuzzy.GTAVNativeActivity"]
        self.assertEqual(len(activities), 1)
        activity = activities[0]
        self.assertEqual(activity.attrib.get(ANDROID+"exported"), "false")
        self.assertEqual(activity.attrib.get(ANDROID+"process"), ":game")
        metadata = {m.attrib.get(ANDROID+"name"): m.attrib.get(ANDROID+"value")
                    for m in activity.findall("meta-data")}
        self.assertEqual(metadata.get("android.app.lib_name"), "ngtr")
        factory = kotlin_source("PostlainComponentFactory", APP)
        self.assertIn("DexClassLoader(", factory)
        self.assertIn("RuntimeHostFolderAccess.allowed(", factory)
        self.assertIn("if(name!=ORIGINAL)return super.instantiateActivity", factory)
        self.assertIn('!apk.canWrite()', factory)
        hub = kotlin_source("RuntimeGameHub")
        self.assertIn("Gameplay still requires on-device verification.", hub)
        self.assertIn("RuntimePersonalImporter.launch(host,folder,type)", hub)

if __name__ == "__main__":
    unittest.main()
