#!/usr/bin/env python3
"""Source-level purity and actual JDK17 compilation; no Android SDK required."""
from pathlib import Path
import re
import shutil
import subprocess
import tempfile

ROOT=Path(__file__).resolve().parent.parent
CORE=ROOT/"platform/core/src/main/java"
TEST=ROOT/"ci/platform/PlatformContractTest.java"
EXPERIENCE_TEST=ROOT/"ci/platform/ExperienceBridgeContractTest.java"
STABILITY_TEST=ROOT/"ci/platform/StabilityContractTest.java"
UI=ROOT/"kl7-gpu-system-app/modules/ui/src/main/java/com/postlain/kl7gpusystem"
EXPERIENCE_SOURCE=UI/"experience/UniversalExperienceAdapters.kt"
assert EXPERIENCE_SOURCE.is_file(), "Migrated Kotlin Experience adapters missing"
# The Android adapter and its dependencies are checked by the actual Gradle
# Kotlin compiler during the APK build, not a Java-only stub compiler.
SOURCES=sorted(CORE.rglob("*.java"))
assert len(SOURCES)>=10, "Incomplete platform core"
assert TEST.is_file() and EXPERIENCE_TEST.is_file() and STABILITY_TEST.is_file()
assert "object UniversalExperienceAdapters" in EXPERIENCE_SOURCE.read_text()
assert shutil.which("java") and shutil.which("javac"), "JDK required"
for source in SOURCES:
    content=source.read_text()
    assert re.search(r"(?m)^package com\.postlain\.(?:platform|kl7gpusystem\.(?:lingua|prism|corepro));$", content), source
    for blocked in ("import android.","import androidx.","import com.android.","import com.google.android.","android.content.","android.app.","android.os."):
        assert blocked not in content, (source,blocked)
    assert "System.loadLibrary" not in content
KMP_JAR=ROOT/"platform/kmp-core/build/libs/kmp-core-jvm.jar"
if not KMP_JAR.is_file():
    jars=sorted((ROOT/"platform/kmp-core/build/libs").glob("*.jar"))
    if len(jars)==1: KMP_JAR=jars[0]
assert KMP_JAR.is_file(),"Compile :platform-kmp-core:jvmJar before Java tests"
KMP_RUNTIME=sorted((ROOT/"platform/kmp-core/build/portable-jvm-runtime").glob("*.jar"))
assert any("kotlin-stdlib" in p.name for p in KMP_RUNTIME), "Missing Kotlin stdlib runtime"
KMP_CP=":".join(map(str,[KMP_JAR,*KMP_RUNTIME]))
with tempfile.TemporaryDirectory(prefix="postlain-universal-") as tmp:
    subprocess.run(["javac","--release","17","-encoding","UTF-8","-cp",KMP_CP,"-d",tmp,
                    *map(str,SOURCES),str(TEST),str(STABILITY_TEST)],cwd=ROOT,check=True)
    subprocess.run(["java","-cp",tmp+":"+KMP_CP,"com.postlain.platform.PlatformContractTest"],cwd=ROOT,check=True)
    subprocess.run(["java","-cp",tmp+":"+KMP_CP,"com.postlain.platform.StabilityContractTest"],cwd=ROOT,check=True)
# Validate Android mapping source ownership, while keeping JDK tests pure.
# The real Android/Kotlin adapter is compiled by Gradle in the APK job.
ANDROID_HOST=ROOT/"kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/corepro"
for name in ("CoreProCapabilities.kt", "AndroidUniversalPlatformHost.kt"):
    source = ANDROID_HOST/name
    assert source.is_file(), ("Migrated Android adapter missing", name)
assert "class AndroidUniversalPlatformHost" in (ANDROID_HOST/"AndroidUniversalPlatformHost.kt").read_text()

print("PURE JAVA17 CORE CONTRACTS + KOTLIN ANDROID ADAPTER OWNERSHIP: PASS")
