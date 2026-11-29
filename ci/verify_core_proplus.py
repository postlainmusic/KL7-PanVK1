#!/usr/bin/env python3
"""Fast foundational contract tests; no Gradle or PanVK rebuild required."""
from pathlib import Path
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent.parent
BASE = ROOT / "kl7-gpu-system-app"
CORE = BASE / "modules/core/src/main/java/com/postlain/kl7gpusystem/corepro"
JAVA = [CORE / name for name in (
    "CoreProEventBus.java", "CoreProSupervisor.java", "CoreProCapabilities.java",
    "CoreProResourcePolicy.java", "CoreProSessionState.java", "CoreProUpdatePolicy.java",
    "CoreProFrameTimeline.java", "CoreProMediaSession.java",
    "CoreProContentIndex.java", "CoreProInputContract.java",
    "CoreProCloudProtocol.java", "CoreProOutbox.java",
    "CoreProPresencePolicy.java", "CoreProDeviceHandoff.java",
    "CoreProRealtimeState.java"
)]
TEST = ROOT / "ci/corepro/CoreProContractTest.java"
for required in JAVA + [TEST, CORE / "AndroidCapabilityProbe.java",
                        CORE / "AndroidCoreProBridge.java",
                        CORE / "AndroidResourceProbe.java", CORE / "AndroidSessionJournal.java"]:
    if not required.is_file():
        raise SystemExit(f"Missing Core PRO+ foundation source: {required}")

manifest = ET.parse(BASE / "app/src/main/AndroidManifest.xml").getroot()
ns = "{http://schemas.android.com/apk/res/android}"
app = manifest.find("application")
assert app is not None and app.attrib.get(ns + "allowBackup") == "false"
assert any(n.attrib.get(ns + "name") == "android.permission.REQUEST_INSTALL_PACKAGES"
           for n in manifest.findall("uses-permission"))
roles = [i for i in manifest.iter("category") if i.attrib.get(ns + "name")
         == "android.intent.category.HOME"]
assert roles, "Native Android HOME intent filter must remain"

host = (BASE / "modules/core/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
for anchor in ("new com.postlain.kl7gpusystem.corepro.AndroidCoreProBridge(this)",
               "corePro.start()", "corePro.foreground()", "corePro.background()",
               "corePro.stop()",
               "corePro.recordFrame(duration)", "void recordOwnCinemaPlayback(boolean active)"):
    assert anchor in host, f"Missing lifecycle bridge: {anchor}"
main_activity = (BASE / "app/src/main/java/com/postlain/kl7gpusystem/MainActivity.java").read_text()
assert "recordOwnCinemaPlayback(active)" in main_activity, "Missing playback bridge call"

javac = shutil.which("javac")
java = shutil.which("java")
if not javac or not java:
    raise SystemExit("A Java JDK is mandatory for Core PRO+ contract tests")
with tempfile.TemporaryDirectory(prefix="postlain-corepro-") as temp:
    subprocess.run([javac, "-encoding", "UTF-8", "-d", temp,
                    *map(str, JAVA), str(TEST)], check=True, cwd=ROOT)
    subprocess.run([java, "-cp", temp, "CoreProContractTest"], check=True, cwd=ROOT)

# Existing compromised *development* signing material is deliberately retained
# for OTA compatibility until the separate production migration is validated.
if (BASE / "app/ci-debug.keystore.b64").exists():
    print("SECURITY BLOCKER: public CI development signing key is NOT production-safe; see issue #6")
print("CORE PRO+ MANIFEST AND LIFECYCLE CONTRACTS: PASS")
