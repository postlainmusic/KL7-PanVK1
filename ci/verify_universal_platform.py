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
UI=ROOT/"kl7-gpu-system-app/modules/ui/src/main/java/com/postlain/kl7gpusystem"
EXPERIENCE_SOURCES=[UI/"lingua/LinguaRuntime.java",UI/"prism/PrismTheme.java",UI/"prism/PrismRuntime.java",UI/"experience/UniversalExperienceAdapters.java"]
SOURCES=sorted(CORE.rglob("*.java"))
assert len(SOURCES)>=10, "Incomplete platform core"
assert TEST.is_file() and EXPERIENCE_TEST.is_file()
assert all(p.is_file() for p in EXPERIENCE_SOURCES), "Experience adapters missing"
assert shutil.which("java") and shutil.which("javac"), "JDK required"
for source in SOURCES:
    content=source.read_text()
    assert "package com.postlain.platform;" in content, source
    for blocked in ("import android.","import androidx.","import com.android.","import com.google.android.","android.content.","android.app.","android.os."):
        assert blocked not in content, (source,blocked)
    assert "System.loadLibrary" not in content
with tempfile.TemporaryDirectory(prefix="postlain-universal-") as tmp:
    subprocess.run(["javac","--release","17","-encoding","UTF-8","-d",tmp,
                    *map(str,SOURCES),*map(str,EXPERIENCE_SOURCES),str(TEST),str(EXPERIENCE_TEST)],cwd=ROOT,check=True)
    subprocess.run(["java","-cp",tmp,"com.postlain.platform.PlatformContractTest"],cwd=ROOT,check=True)
    subprocess.run(["java","-cp",tmp,"com.postlain.platform.ExperienceBridgeContractTest"],cwd=ROOT,check=True)
print("PURE JAVA17 CORE; NO ANDROID SDK: PASS")
