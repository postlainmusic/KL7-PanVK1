#!/usr/bin/env python3
"""Kotlin Android integration contracts: diagnostics, storage and console adapter."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "kl7-gpu-system-app"
SOURCE = "src/main/java/com/postlain/kl7gpusystem"
A = "{http://schemas.android.com/apk/res/android}"

def read(module, name):
    path = APP / module / SOURCE / (name + ".kt")
    if not path.is_file():
        raise AssertionError(f"Missing Kotlin implementation: {path.relative_to(ROOT)}")
    return path.read_text(encoding="utf-8")

def require(test, source, *tokens):
    for token in tokens:
        with test.subTest(required=token):
            test.assertIn(token, source)

class AndroidKotlinIntegrations(unittest.TestCase):
    def test_logging_is_bounded_and_redacted(self):
        source = read("modules/storage", "PostlainLogger")
        require(self, source, "MAX_LOG", "MAX_QUEUE", "pending.jsonl",
                "privateDir(", "publicDir(", "sanitize(",
                "[REDACTED]", "[LOCAL_PATH]", "pendingBatch(",
                "acknowledge(", "syncPublic()", "postlain-diagnostics")
        self.assertNotIn("getSystemLogs(", source)

    def test_crash_and_anr_attributed_to_own_process(self):
        source = read("app", "PostlainApplication")
        require(self, source, "PostlainLogger.initialize(this)",
                "Thread.setDefaultUncaughtExceptionHandler",
                "getHistoricalProcessExitReasons", "REASON_CRASH_NATIVE",
                "REASON_ANR", "256L * 1024", "NATIVE_TOMBSTONE_CAPTURED",
                'PostlainLogger.fatal(', ':postlain_runtime')

    def test_remote_diagnostics_require_consent_and_acknowledgement(self):
        source = read("modules/android-host", "DiagnosticsAgent")
        require(self, source, 'connectionState != "APPROVED"',
                "enabled()", "running", "uploadQueuedLogs()",
                "PostlainLogger.pendingBatch(16)",
                'response.optString("status") == "stored"',
                "PostlainLogger.acknowledge(batch)")
        self.assertLess(source.index('response.optString("status") == "stored"'),
                        source.index("PostlainLogger.acknowledge(batch)"))

    def test_diagnostics_call_sites_and_module_owner(self):
        host = read("modules/android-host", "ConsoleHost")
        system = read("modules/system", "SystemScreen")
        runtime = read("modules/library", "GameRuntimeBridge")
        updater = read("modules/updater", "PostlainUpdater")
        require(self, host, "PostlainLogger.syncPublic()",
                'PostlainLogger.info("launcher","TAB_OPEN",name)',
                'PostlainLogger.captureReport("gpu",')
        require(self, system, 'PostlainLogger.error("gpu","GRAPHICS_REPORT_JNI",failure)')
        require(self, runtime, 'PostlainLogger.error("runtime","ENGINE_LAUNCH",failure)')
        require(self, updater, 'PostlainLogger.error("updater","APK_VERIFICATION_REJECTED",security)')
        gradle = (APP / "modules/updater/build.gradle.kts").read_text()
        self.assertIn('implementation(project(":modules:storage"))', gradle)

    def test_storage_preserves_games_and_rejects_symlinks(self):
        source = read("modules/storage", "PostlainStorage")
        require(self, source, 'const val NAME = "POSTLAIN_LAUNCHER"',
                '"Games"', 'File(publicPath(), "launcherdata")',
                '.postlain-storage-v2', "Protected Games path encountered",
                "Files.isSymbolicLink(", "migrateSharedStorage(",
                "ensurePublicFolders(", "inside(file: File, parent: File)")
        self.assertNotIn("deleteRecursive", source)
        self.assertNotIn("deleteOnExit", source)

    def test_storage_access_is_permissioned_and_scoped(self):
        source = read("modules/storage", "PostlainStorage")
        require(self, source, "Environment.isExternalStorageManager()",
                "Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION",
                "Intent.ACTION_OPEN_DOCUMENT_TREE",
                "takePersistableUriPermission(", "hasAllFilesAccess()",
                "ensureLegacyFolders(", "fun result(")
        manifest = ET.parse(APP / "app/src/main/AndroidManifest.xml").getroot()
        declared = {p.get(A+"name") for p in manifest.findall("uses-permission")}
        self.assertIn("android.permission.MANAGE_EXTERNAL_STORAGE", declared)

    def test_storage_bridge_routes_through_port_not_core(self):
        host = read("modules/android-host", "ConsoleHost")
        contract = read("modules/android-host", "CoreFeaturePort")
        adapter = read("app", "AppFeaturePort")
        for call in ("storageResume()", "storageFirstRun()", "storageResult("):
            self.assertIn("features()."+call, host)
        for signature in ("fun storageResume()", "fun storageFirstRun()",
                          "fun storageResult(requestCode:Int,resultCode:Int,data:Intent?):Boolean"):
            self.assertIn(signature, contract)
        for actual in ("PostlainStorage.onResume(host)",
                       "PostlainStorage.firstRun(host)",
                       "PostlainStorage.result(host,requestCode,resultCode,data)"):
            self.assertIn(actual, adapter)
        self.assertNotIn("PostlainStorage.", host)

    def test_console_host_uses_kotlin_adapter_and_controller_navigation(self):
        activity = read("app", "MainActivity")
        host = read("modules/android-host", "ConsoleHost")
        ui = read("modules/ui", "FeatureHost")
        self.assertIn("class MainActivity", activity)
        self.assertIn("ConsoleHost()", activity)
        require(self, host, "abstract class ConsoleHost : FeatureHost()",
                "shell.addView(mainBackground.view()",
                "DesignContract.sections()",
                "KEYCODE_BUTTON_L1", "KEYCODE_BUTTON_R1",
                "CoreProInputContract.Source.CONTROLLER",
                "CoreProInputContract.Action.NEXT_SECTION",
                "features().updaterCheck(false)",
                "features().updaterForeground(true)")
        self.assertIn("abstract class FeatureHost : Activity()", ui)
        self.assertNotIn("PostlainUpdater.", host)
        self.assertNotIn("PostlainStorage.", host)

if __name__ == "__main__":
    unittest.main()
