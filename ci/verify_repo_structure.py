#!/usr/bin/env python3
"""Enforce active first-party source boundaries; vendor Mesa is intentionally excluded."""
import sys,json
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/"tools"))
from repo_intelligence import analyze
sys.path.insert(0,str(ROOT/"ci"))
from diagnostics_contract import validate_index
data=analyze()
permanent_workflows = {"postlain-build.yml", "postlain-gpu-driver.yml"}
workflow_files = set(data["workflow_files"])
assert permanent_workflows <= workflow_files, workflow_files
# Temporary test workflows are allowed during testing, not as permanent pipelines.
import re
assert all(re.fullmatch(r"temp-[a-z0-9][a-z0-9-]*\.ya?ml", name) for name in workflow_files - permanent_workflows), workflow_files
for p in ("platform/windows-poc","platform/windows-installer","ci/build_windows_poc.ps1","ci/windows_icon.py",".github/workflows/postlain-windows-poc.yml"):
 assert not (ROOT/p).exists(),p
for p in ("ci/verify_ui_sync.py","ci/verify_universal_platform.py","ci/verify_console_architecture.py","ci/platform/CoreProHostContractTest.java"):
 text=(ROOT/p).read_text()
 assert "platform/windows-poc" not in text and "WindowsPlatformHost" not in text,p
assert set(json.loads((ROOT/"design-system/contract.json").read_text())["platforms"])=={"android"}
continuum=(ROOT/"services/continuum-worker/src/index.js").read_text()
for legacy in ("windows-x64/developer/", "postlain-windows-poc.yml", "POSTLAIN.exe"):
 assert legacy not in continuum,legacy
settings=(ROOT/"kl7-gpu-system-app/settings.gradle.kts").read_text()
for module in data["modules"]:
 if module == "cinema":
  assert 'include(":modules:cinema")' not in settings
 else:
  assert 'include(":modules:'+module+'")' in settings
for p in ("AGENTS.md","POSTLAIN_RULES.md","docs/architecture/REPOSITORY_MAP.md","diagnostics/reports/latest.json","diagnostics/reports/README.md"):
 assert (ROOT/p).is_file(),p
latest=json.loads((ROOT/"diagnostics/reports/latest.json").read_text())
validate_index(latest)
assert "ci/sync_diagnostic_reports.py" in (ROOT/".github/workflows/postlain-build.yml").read_text()
# Suspended Cinema is UI-only and excluded from the APK/Gradle dependency graph.
workflow=(ROOT/".github/workflows/postlain-build.yml").read_text()
app_gradle=(ROOT/"kl7-gpu-system-app/app/build.gradle.kts").read_text()
app_java=(ROOT/"kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem/MainActivity.java").read_text()
assert ':modules:cinema:assembleDebug' not in workflow
assert 'POSTLAIN_FROZEN_CINEMA_AAR' not in workflow
assert 'project(":modules:cinema")' not in app_gradle
assert 'CinemaScreen.' not in app_java and 'CinemaPlayer.' not in app_java
assert 'CinemaAvailability.message(linguaLocaleTag())' in app_java
# Host is an Android integration component, not a Core implementation.
host_file = ROOT/"kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java"
assert host_file.is_file()
assert "extends FeatureHost" in host_file.read_text()
assert (ROOT/"kl7-gpu-system-app/modules/ui/src/main/java/com/postlain/kl7gpusystem/FeatureHost.java").is_file()
assert not (ROOT/"kl7-gpu-system-app/modules/core/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").exists()
host_gradle = (ROOT/"kl7-gpu-system-app/modules/android-host/build.gradle.kts").read_text()
assert 'api(project(":modules:core"))' in host_gradle
assert 'api(project(":modules:ui"))' in host_gradle
for dependent in ("home", "library", "system"):
 dep_script=(ROOT/f"kl7-gpu-system-app/modules/{dependent}/build.gradle.kts").read_text()
 assert 'implementation(project(":modules:android-host"))' not in dep_script
 assert 'implementation(project(":modules:ui"))' in dep_script
 screen_sources=list((ROOT/f"kl7-gpu-system-app/modules/{dependent}/src/main/java").rglob("*.java"))
 assert screen_sources,dependent
 assert all("ConsoleHost" not in source.read_text(encoding="utf-8") for source in screen_sources),dependent
assert 'include(":modules:android-host")' in settings
active = [name for name in data["modules"] if name != "cinema"]
assert len(active) == 14 and "android-host" in active, active
assert all('implementation(project(":modules:' + name + '"))' in app_gradle
           or '"' + name + '"' in app_gradle for name in active)
assert 'POSTLAIN_FORGE_COORDINATES' in app_gradle
# Architectural gate: Core is independent of every Android feature project.
core_gradle=(ROOT/"kl7-gpu-system-app/modules/core/build.gradle.kts").read_text()
for feature in ("boot", "background", "audio", "ui", "storage", "updater"):
 assert 'project(":modules:'+feature+'")' not in core_gradle
assert (ROOT/"kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/CoreFeaturePort.java").is_file()
assert not (ROOT/"kl7-gpu-system-app/modules/core/src/main/java/com/postlain/kl7gpusystem/CoreFeaturePort.java").exists()
assert not list((ROOT/"kl7-gpu-system-app/modules/core/src/main/java/com/postlain/kl7gpusystem/corepro").glob("*.java"))
assert not list((ROOT/"kl7-gpu-system-app/modules/core/src/main/java/com/postlain/kl7gpusystem/lingua").glob("Android*.java"))
assert "androidx.documentfile:documentfile" not in core_gradle
assert not (ROOT/"kl7-gpu-system-app/modules/core/src/main/java/com/postlain/kl7gpusystem/lingua/LinguaPackVerifier.java").exists()
assert (ROOT/"platform/core/src/main/java/com/postlain/kl7gpusystem/lingua/LinguaPackVerifier.java").is_file()
assert not list((ROOT/"kl7-gpu-system-app/modules/core/src/main/java").rglob("*.java"))
assert (ROOT/"kl7-gpu-system-app/modules/storage/src/main/java/com/postlain/kl7gpusystem/PostlainLogger.java").is_file()
assert 'implementation(project(":modules:storage"))' in host_gradle
assert (ROOT/"kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem/AppFeaturePort.java").is_file()
assert "implements CoreFeaturePort" in (ROOT/"kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem/AppFeaturePort.java").read_text()
# CI APK must consume checksum-verified Maven binaries, not Gradle source projects.
assert "POSTLAIN-FORGE-Binary-Maven" in workflow
assert "POSTLAIN_FORGE_COORDINATES" in workflow
assert "POSTLAIN_FORGE_MAVEN_REPO" in workflow
assert "FORGE_BINARY_ONLY" in workflow
assert "POSTLAIN_FORGE_COORDINATES" in app_gradle
assert "FORGE binary mode requires both Maven repository and verified coordinates" in app_gradle
assert "Invalid FORGE binary coordinate for $module" in app_gradle
binary_source = (ROOT/"ci/forge/binary_repository.py").read_text()
assert "Unexpected or missing FORGE Maven repository files" in binary_source
assert '"compileOnly": "provided"' in binary_source
assert (ROOT/"ci/forge/binary_repository.py").is_file()
assert "FORGE coordinate inventory must exactly match the active Android modules" in app_gradle
for contract_path in ("tests/test_core_feature_port.py", "tests/test_forge_binary_repository.py"):
 contract_source = (ROOT/contract_path).read_text()
 assert "modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java" in contract_source
print("POSTLAIN Android-only monorepo structure PASS (source-level)")
