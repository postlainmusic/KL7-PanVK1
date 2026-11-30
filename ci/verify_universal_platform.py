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
SOURCES=sorted(CORE.rglob("*.java"))
assert len(SOURCES)>=10, "Incomplete platform core"
assert TEST.is_file()
assert shutil.which("java") and shutil.which("javac"), "JDK required"
for source in SOURCES:
    content=source.read_text()
    assert "package com.postlain.platform;" in content, source
    for blocked in ("import android.","import androidx.","import com.android.","import com.google.android.","android.content.","android.app.","android.os."):
        assert blocked not in content, (source,blocked)
    assert "System.loadLibrary" not in content
with tempfile.TemporaryDirectory(prefix="postlain-universal-") as tmp:
    subprocess.run(["javac","--release","17","-encoding","UTF-8","-d",tmp,
                    *map(str,SOURCES),str(TEST)],cwd=ROOT,check=True)
    subprocess.run(["java","-cp",tmp,"com.postlain.platform.PlatformContractTest"],cwd=ROOT,check=True)
print("PURE JAVA17 CORE; NO ANDROID SDK: PASS")
