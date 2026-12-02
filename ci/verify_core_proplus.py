#!/usr/bin/env python3
"""Fast foundational contract tests; no Gradle or PanVK rebuild required."""
from pathlib import Path
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET
import re

ROOT = Path(__file__).resolve().parent.parent
BASE = ROOT / "kl7-gpu-system-app"
CORE = BASE / "modules/android-host/src/main/java/com/postlain/kl7gpusystem/corepro"
SHARED = ROOT / "platform/core/src/main/java/com/postlain/kl7gpusystem/corepro"
JAVA = [SHARED / name for name in (
    "CoreProEventBus.java", "CoreProSupervisor.java",
    "CoreProResourcePolicy.java", "CoreProSessionState.java", "CoreProUpdatePolicy.java",
    "CoreProFrameTimeline.java", "CoreProMediaSession.java",
    "CoreProContentIndex.java", "CoreProInputContract.java",
    "CoreProCloudProtocol.java", "CoreProOutbox.java",
    "CoreProPresencePolicy.java", "CoreProDeviceHandoff.java",
    "CoreProRealtimeState.java"
)]
KOTLIN_HOST = [CORE / name for name in (
    "CoreProCapabilities.kt", "AndroidCapabilityProbe.kt",
    "AndroidCoreProBridge.kt", "AndroidResourceProbe.kt",
    "AndroidSessionJournal.kt"
)]
TEST = ROOT / "ci/corepro/CoreProContractTest.java"
for required in JAVA + KOTLIN_HOST + [TEST]:
    if not required.is_file():
        raise SystemExit(f"Missing Core PRO+ foundation source: {required}")

# Android-host capability registry is Kotlin, not part of the portable javac classpath.
# Check its API and immutable-state invariants here; Android builds compile the code.
capability_source = KOTLIN_HOST[0].read_text(encoding="utf-8")
for contract in ("enum class Key", "enum class Status", "HOME_ROLE",
                 "REQUIRES_CONSENT", "UNKNOWN", "PortableRevisionedSnapshot",
                 "fun snapshot(): Map<Key,Entry>", "@Synchronized fun replace",
                 "Collections.unmodifiableMap", "entry.key == key"):
    assert contract in capability_source, f"Missing Kotlin capability contract: {contract}"

manifest = ET.parse(BASE / "app/src/main/AndroidManifest.xml").getroot()
ns = "{http://schemas.android.com/apk/res/android}"
app = manifest.find("application")
assert app is not None and app.attrib.get(ns + "allowBackup") == "false"
assert any(n.attrib.get(ns + "name") == "android.permission.REQUEST_INSTALL_PACKAGES"
           for n in manifest.findall("uses-permission"))
roles = [i for i in manifest.iter("category") if i.attrib.get(ns + "name")
         == "android.intent.category.HOME"]
assert roles, "Native Android HOME intent filter must remain"

host = (BASE / "modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.kt").read_text()
for anchor in ("AndroidCoreProBridge(this)", "corePro.start()",
               "corePro.foreground()", "corePro.background()",
               "corePro.stop()", "corePro.recordFrame("):
    assert anchor in host, f"Missing lifecycle bridge: {anchor}"
main_activity = (BASE / "app/src/main/java/com/postlain/kl7gpusystem/MainActivity.kt").read_text()
assert 'recordOwnCinemaPlayback(' not in main_activity, (
    "Suspended Cinema must not launch playback reporting"
)

javac = shutil.which("javac")
java = shutil.which("java")
if not javac or not java:
    raise SystemExit("A Java JDK is mandatory for Core PRO+ contract tests")
# Prefer the verified artifact provided by the quality job; local builds use sources.
import os
PREBUILT = os.environ.get("POSTLAIN_PREBUILT_CORE_JAR")
if PREBUILT:
    KMP_JAR = Path(PREBUILT)
    assert KMP_JAR.is_file(), "Missing quality-tested Core artifact"
    KMP_RUNTIME = sorted((KMP_JAR.parent.parent / "runtime").glob("*.jar"))
else:
    KMP_JAR = ROOT / "platform/kmp-core/build/libs/kmp-core-jvm.jar"
    if not KMP_JAR.is_file():
        jars = sorted((ROOT / "platform/kmp-core/build/libs").glob("*.jar"))
        if len(jars) == 1:
            KMP_JAR = jars[0]
    KMP_RUNTIME = sorted((ROOT / "platform/kmp-core/build/portable-jvm-runtime").glob("*.jar"))
assert KMP_JAR.is_file(), "Portable Core JVM jar missing"
assert any("kotlin-stdlib" in p.name for p in KMP_RUNTIME), "Missing Kotlin stdlib runtime"
KMP_CP = ":".join(map(str, [KMP_JAR, *KMP_RUNTIME]))
with tempfile.TemporaryDirectory(prefix="postlain-corepro-") as temp:
    subprocess.run([javac, "-encoding", "UTF-8", "-cp", KMP_CP, "-d", temp,
                    *map(str, JAVA), str(TEST)], check=True, cwd=ROOT)
    subprocess.run([java, "-cp", temp+":"+KMP_CP, "CoreProContractTest"], check=True, cwd=ROOT)

# Existing compromised *development* signing material is deliberately retained
# for OTA compatibility until the separate production migration is validated.
if (BASE / "app/ci-debug.keystore.b64").exists():
    print("SECURITY BLOCKER: public CI development signing key is NOT production-safe; see issue #6")
# Preserve cross-platform purity and detect Gradle module graph regressions.
modules = {p.name: p for p in (BASE / "modules").iterdir()
           if p.is_dir() and (p / "build.gradle.kts").is_file()}
graph = {}
for name, path in modules.items():
    content = (path / "build.gradle.kts").read_text()
    dependencies = set(re.findall(r'project\(":modules:([a-zA-Z0-9_-]+)"\)', content))
    assert dependencies <= modules.keys(), f"Unknown dependency of {name}: {dependencies - modules.keys()}"
    graph[name] = dependencies
visited, active = set(), set()
def visit(name):
    assert name not in active, f"Gradle cycle detected at {name}"
    if name in visited:
        return
    active.add(name)
    for dependency in graph[name]:
        visit(dependency)
    active.remove(name)
    visited.add(name)
for module in graph:
    visit(module)
for source in SHARED.glob("CorePro*.java"):
    content = source.read_text()
    assert not re.search(r'^import\s+android\.', content, re.MULTILINE), f"Android leaked into portable core: {source.name}"
system = (BASE / "modules/system/src/main/java/com/postlain/kl7gpusystem/SystemScreen.kt").read_text()
assert 'host.coreDiagnosticReport()' in system and '"CORE PRO+"'.lower() in system.lower()
assert 'fun coreDiagnosticReport()' in host
assert "PRODUCTION_SIGNING_BLOCKED" in (ROOT / ".github/workflows/postlain-build.yml").read_text()
print(f"CORE PRO+ MODULE DAG, PORTABILITY AND SECURITY GUARDS: PASS ({len(graph)} modules)")

# Source-level guard: inactive tabs must not keep cinematic background redraws alive.
background = (BASE / "modules/background/src/main/java/com/postlain/kl7gpusystem/MainBackground.kt").read_text()
glass = (BASE / "modules/background/src/main/java/com/postlain/kl7gpusystem/HomeGlass.kt").read_text()
artwork = (BASE / "modules/background/src/main/java/com/postlain/kl7gpusystem/HomeArtworkView.kt").read_text()
diagnostics = (BASE / "modules/android-host/src/main/java/com/postlain/kl7gpusystem/DiagnosticsAgent.kt").read_text()
assert "fun setSceneAnimated(enabled:" in background
assert 'setSceneAnimated(v3MotionEnabled()&&"HOME".equals(name))' in host
assert "motion && active && isShown" in glass
assert "animated&&animationActive&&isShown" in artwork
assert "Last successful check:" in diagnostics
assert "lastSuccessfulCheck" in diagnostics and "last_success" in diagnostics
system = (BASE / "modules/system/src/main/java/com/postlain/kl7gpusystem/SystemScreen.kt").read_text()
assert 'host.openSystemSection("PERMISSIONS")' in system, "Permission center must be reachable"
assert "host::requestCoreHomeRole" in system and "host::requestCoreNotifications" in system
assert "createRequestRoleIntent" in host and "requestPermissions(" in host
assert "PACKAGE_USAGE_STATS" not in (BASE / "app/src/main/AndroidManifest.xml").read_text(), "Usage access must not be silently added"
print("CORE PRO+ EXPLICIT PERMISSION REQUEST UI: PASS")
print("CORE PRO+ BACKGROUND REDRAW AND DIAGNOSTICS STATUS CONTRACT: PASS")
print("CORE PRO+ MANIFEST AND LIFECYCLE CONTRACTS: PASS")
