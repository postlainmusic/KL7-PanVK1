#!/usr/bin/env python3
"""POSTLAIN persistent diagnostics API/consent contract, alongside Android compile."""
from pathlib import Path
p=Path("kl7-gpu-system-app")
storage=(p/"modules/storage/src/main/java/com/postlain/kl7gpusystem/PostlainLogger.java").read_text()
app=(p/"app/src/main/java/com/postlain/kl7gpusystem/PostlainApplication.java").read_text()
manifest=(p/"app/src/main/AndroidManifest.xml").read_text()
diag=(p/"modules/android-host/src/main/java/com/postlain/kl7gpusystem/DiagnosticsAgent.java").read_text()
host=(p/"modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
system=(p/"modules/system/src/main/java/com/postlain/kl7gpusystem/SystemScreen.java").read_text()
runtime=(p/"modules/library/src/main/java/com/postlain/kl7gpusystem/GameRuntimeBridge.java").read_text()
ota=(p/"modules/updater/src/main/java/com/postlain/kl7gpusystem/PostlainUpdater.java").read_text()
updater_gradle=(p/"modules/updater/build.gradle.kts").read_text()
assert 'android:name=".PostlainApplication"' in manifest
assert 'PostlainLogger.initialize(this)' in app
assert 'Thread.setDefaultUncaughtExceptionHandler' in app
assert 'getHistoricalProcessExitReasons' in app
assert 'REASON_CRASH_NATIVE' in app and 'REASON_ANR' in app
assert 'Environment.getExternalStorageDirectory(),"POSTLAIN_LAUNCHER/launcherdata"' in storage
assert 'app.getFilesDir(),"postlain-diagnostics"' in storage
assert 'MAX_LOG' in storage and 'pending.jsonl' in storage
assert 'pendingBatch' in storage and 'acknowledge(JSONArray sent)' in storage
assert '[REDACTED]' in storage and 'LOCAL_PATH' in storage
assert 'PostlainLogger.syncPublic()' in host
assert 'PostlainLogger.info("launcher","TAB_OPEN",name)' in host
assert 'PostlainLogger.captureReport("gpu"' in host
assert 'PostlainLogger.error("gpu","GRAPHICS_REPORT_JNI",failure)' in system
assert 'PostlainLogger.error("runtime","ENGINE_LAUNCH",failure)' in runtime
assert 'PostlainLogger.error("updater","APK_VERIFICATION_REJECTED",security)' in ota
assert 'implementation(project(":modules:storage"))' in updater_gradle
assert 'uploadQueuedLogs()' in diag and 'PostlainLogger.pendingBatch(16)' in diag
assert 'PostlainLogger.acknowledge(batch)' in diag
assert 'if(!"APPROVED".equals(status)||!enabled()||!running)return' in diag
assert '"stored".equals(response.optString("status"))' in diag
assert 'PostlainLogger.pendingBatch(12)' in diag
assert 'Log.w("POSTLAIN_DIAG","Diagnostic batch retry:' in diag
print("POSTLAIN persistent Logs, native crash breadcrumbs and owner-approved GitHub relay: PASS")

# Runtime host exits and uncaught errors are attributed to the runtime component.
application=Path("kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem/PostlainApplication.java").read_text()
assert 'Application.getProcessName()' in application
assert 'endsWith(":postlain_runtime")' in application
assert 'PostlainLogger.fatal(isRuntime?"runtime":"launcher"' in application
assert 'runtimeProcess?"runtime":"launcher"' in application

# Private, bounded Android tombstone capture from our own native runtime process.
assert 'item.getTraceInputStream()' in application
assert '256*1024' in application
assert 'NATIVE_TOMBSTONE_CAPTURED' in application
assert 'postlain-diagnostics/tombstones' in application
