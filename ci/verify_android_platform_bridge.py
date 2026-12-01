#!/usr/bin/env python3
"""Source guard: Android capability adapter uses existing probe, no new privileges."""
from pathlib import Path
ROOT=Path(__file__).resolve().parent.parent
BASE=ROOT/"kl7-gpu-system-app"
settings=(BASE/"settings.gradle.kts").read_text()
core_gradle=(BASE/"modules/core/build.gradle.kts").read_text()
ui_gradle=(BASE/"modules/ui/build.gradle.kts").read_text()
bridge=(BASE/"modules/android-host/src/main/java/com/postlain/kl7gpusystem/corepro/AndroidCoreProBridge.java").read_text()
adapter=(BASE/"modules/android-host/src/main/java/com/postlain/kl7gpusystem/corepro/AndroidUniversalPlatformHost.java").read_text()
manifest=(BASE/"app/src/main/AndroidManifest.xml").read_text()
assert 'include(":platform-core")' in settings
assert 'file("../platform/core")' in settings
assert 'api(project(":platform-core"))' in core_gradle
assert 'api(project(":platform-core"))' in ui_gradle
assert "implements PlatformHost" in adapter
assert "CoreProCapabilities" in adapter and "original.snapshot()" in adapter
assert "new AndroidUniversalPlatformHost(this.context, capabilities)" in bridge
assert "new CoreProRuntime(" in bridge
for call in ("runtime.start()", "runtime.foreground()", "runtime.background()", "runtime.stop()", "runtime.refresh()"):
    assert call in bridge, "Missing lifecycle bridge: "+call
assert "AndroidCapabilityProbe.inspect(context)" in bridge
for risky in ("getSystemService", "requestPermissions(", "startService(", "System.loadLibrary", "Thread.sleep(", "new Thread("):
    assert risky not in adapter, "Host adapter must remain read-only and lightweight: "+risky
for permission in ("android.permission.QUERY_ALL_PACKAGES","android.permission.PACKAGE_USAGE_STATS","android.permission.BIND_ACCESSIBILITY_SERVICE"):
    assert permission not in manifest, "Unexpected privileged/usage permission: "+permission
assert "com.postlain.kl7gpusystem" in (BASE/"app/build.gradle.kts").read_text()
print("ANDROID UNIVERSAL HOST SOURCE CONTRACT: PASS")
