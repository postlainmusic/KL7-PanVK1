#!/usr/bin/env python3
"""Fail-closed foundation gate: portable JDK, architecture and evidence truth."""
from pathlib import Path
import json
from diagnostics_contract import validate_index
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
CORE = ROOT / "platform/core/src/main/java"
EXPERIENCE = ROOT / "platform/experience/src/main/java"
TEST = ROOT / "ci/platform/FoundationContractTest.java"
PAYLOAD_TEST = ROOT / "ci/platform/VerifiedPayloadContractTest.java"
sources = sorted(CORE.rglob("*.java")) + sorted(EXPERIENCE.rglob("*.java"))
assert sources and TEST.is_file() and PAYLOAD_TEST.is_file(), "Portable contract sources missing"
for source in sources:
    code = source.read_text(encoding="utf-8")
    for forbidden in (
        "import android.", "import androidx.", "import com.android.",
        "android.content.", "android.os.", "System.loadLibrary(",
    ):
        assert forbidden not in code, (str(source), forbidden)
KMP_JAR=ROOT/"platform/kmp-core/build/libs/kmp-core-jvm.jar"
if not KMP_JAR.is_file():
    jars=sorted((ROOT/"platform/kmp-core/build/libs").glob("*.jar"))
    if len(jars)==1: KMP_JAR=jars[0]
assert KMP_JAR.is_file(),"Compile :platform-kmp-core:jvmJar before Java tests"
KMP_RUNTIME=sorted((ROOT/"platform/kmp-core/build/portable-jvm-runtime").glob("*.jar"))
assert any("kotlin-stdlib" in p.name for p in KMP_RUNTIME), "Missing Kotlin stdlib runtime"
KMP_CP=":".join(map(str,[KMP_JAR,*KMP_RUNTIME]))
with tempfile.TemporaryDirectory(prefix="postlain-foundation-") as out:
    subprocess.run(["javac", "--release", "17", "-encoding", "UTF-8", "-cp", KMP_CP, "-d", out,
                    *map(str, sources), str(TEST), str(PAYLOAD_TEST)], check=True, cwd=ROOT)
    subprocess.run(["java", "-cp", out+":"+KMP_CP, "com.postlain.platform.FoundationContractTest"],
                   check=True, cwd=ROOT)
    subprocess.run(["java", "-cp", out+":"+KMP_CP, "com.postlain.platform.VerifiedPayloadContractTest"],
                   check=True, cwd=ROOT)
settings = (ROOT / "kl7-gpu-system-app/settings.gradle.kts").read_text()
assert 'include(":platform-core")' in settings
assert 'include(":platform-experience")' in settings
assert 'include(":app")' in settings
inventory = json.loads((ROOT / "diagnostics/reports/latest.json").read_text())
validate_index(inventory)
workflow_files = {p.name for p in (ROOT / ".github/workflows").iterdir()
                  if p.is_file() and p.suffix in (".yml", ".yaml")}
permanent = {"postlain-build.yml", "postlain-gpu-driver.yml"}
assert permanent <= workflow_files
import re
assert all(re.fullmatch(r"temp-[a-z0-9][a-z0-9-]*\\.ya?ml", name)
           for name in workflow_files - permanent), workflow_files
assert not (ROOT / "platform/windows-poc").exists()
print("POSTLAIN FOUNDATION SOURCE GATE: PASS (not device acceptance)")
