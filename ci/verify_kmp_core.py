#!/usr/bin/env python3
"""Verify an Android-consumed, actual Kotlin Multiplatform commonMain boundary."""
from pathlib import Path
import re

ROOT=Path(__file__).resolve().parents[1]
MODULE=ROOT/"platform/kmp-core"
BUILD=(MODULE/"build.gradle.kts").read_text()
SETTINGS=(ROOT/"kl7-gpu-system-app/settings.gradle.kts").read_text()
ROOT_BUILD=(ROOT/"kl7-gpu-system-app/build.gradle.kts").read_text()
ANDROID_BUILD=(ROOT/"kl7-gpu-system-app/modules/core/build.gradle.kts").read_text()
POLICY=MODULE/"src/commonMain/kotlin/com/postlain/foundation/PortableCorePolicy.kt"
TEST=MODULE/"src/commonTest/kotlin/com/postlain/foundation/PortableCorePolicyTest.kt"
ANDROID_CONFIG=(ROOT/"kl7-gpu-system-app/modules/ui/src/main/java/com/postlain/kl7gpusystem/PostlainExperienceConfig.kt").read_text()
ANDROID_HOST=(ROOT/"kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.kt").read_text()
FORGE=(ROOT/"ci/modular/detect_changes.py").read_text()
WORKFLOW=(ROOT/".github/workflows/postlain-build.yml").read_text()

assert "org.jetbrains.kotlin.multiplatform" in ROOT_BUILD and "org.jetbrains.kotlin.multiplatform" in BUILD
assert "jvm()" in BUILD and "jvmToolchain(17)" in BUILD
assert "linuxX64()" in BUILD, "Second independent KMP target missing"
assert 'include(":platform-kmp-core")' in SETTINGS
assert 'api(project(":platform-kmp-core"))' in ANDROID_BUILD
assert POLICY.is_file() and TEST.is_file()
source=POLICY.read_text()
for forbidden in ("import android.", "import androidx.", "import java.", "System.loadLibrary", "java.io.", "java.net."):
    assert forbidden not in source, forbidden
assert "PortableCorePolicy.requireExperienceCompatibility" in ANDROID_CONFIG
assert "PortableCorePolicy.activationDecision" in ANDROID_HOST
assert '"platform/kmp-core/**"' in FORGE
assert ":platform-kmp-core:jvmTest" in WORKFLOW
assert "'platform/kmp-core/src/**'" in WORKFLOW
for file in ("PortableFoundation.kt","PortableCorePro.kt","PortableRuntimeState.kt","PortableAppearance.kt"):
    assert (MODULE/"src/commonMain/kotlin/com/postlain/foundation"/file).is_file(), file
for file in ("PortableFoundationTest.kt","PortableCoreProTest.kt","PortableRuntimeStateTest.kt","PortableAppearanceTest.kt"):
    assert (MODULE/"src/commonTest/kotlin/com/postlain/foundation"/file).is_file(), file
for java_name,portable_name in (
    ("CoreProResourcePolicy.java","PortableResourcePolicy.evaluate"),
    ("CoreProFrameTimeline.java","PortableFrameTimeline"),
    ("CoreProMediaSession.java","PortableMediaState"),
    ("CoreProSessionState.java","PortableSessionPolicy"),
    ("CoreProExperienceNavigator.java","PortableNavigationReducer"),
    ("CoreProRealtimeState.java","PortableRealtimeState"),
):
    java=(ROOT/"platform/core/src/main/java/com/postlain/kl7gpusystem/corepro"/java_name).read_text()
    assert portable_name in java, (java_name,portable_name)
for file in ("PortableModuleLifecycle.kt","PortableCollections.kt"):
    assert (MODULE/"src/commonMain/kotlin/com/postlain/foundation"/file).is_file(), file
for file in ("PortableModuleLifecycleTest.kt","PortableCollectionsTest.kt"):
    assert (MODULE/"src/commonTest/kotlin/com/postlain/foundation"/file).is_file(), file
assert "PortableModuleGraph" in (ROOT/"platform/core/src/main/java/com/postlain/platform/ModuleRegistry.java").read_text()
assert "PortableServiceSupervisor" in (ROOT/"platform/core/src/main/java/com/postlain/kl7gpusystem/corepro/CoreProSupervisor.java").read_text()
assert "PortableOutbox" in (ROOT/"platform/core/src/main/java/com/postlain/kl7gpusystem/corepro/CoreProOutbox.java").read_text()
assert "stagePortableJvmRuntime" in WORKFLOW

# Enforce dependency direction across all commonMain sources, not just one policy file.
common_sources = sorted((MODULE / "src/commonMain").rglob("*.kt"))
assert common_sources, "Empty portable commonMain"
for portable_source in common_sources:
    code = portable_source.read_text(encoding="utf-8")
    for forbidden in ("import android.", "import androidx.", "import java.",
                      "import javax.", "import sun.", "System.loadLibrary",
                      "java.io.", "java.net.", "android.content.", "android.os."):
        assert forbidden not in code, (portable_source, forbidden)
    if portable_source.name != "PortableJvmInterop.kt":
        assert not re.search(r"(?m)^\s*(?:expect|actual)\s+", code), (portable_source, "Unexpected platform-specific declaration")
    assert "@Synchronized" not in code, (portable_source, "JVM monitor leaked into commonMain")
assert "implementation(project(\":platform-kmp-core\"))" in (ROOT/"platform/core/build.gradle.kts").read_text(), "Portable core dependency missing"

# A green JVM build alone must never be counted as 100% multi-target validation.
assert "jvm()" in BUILD and "linuxX64()" in BUILD and "commonTest" in BUILD
assert not any((MODULE / "src").glob("androidMain")) or (MODULE / "src/androidMain").is_dir()
# The legacy Java Experience surface must delegate deterministic logic to commonMain.
experience = ROOT / "platform/experience/src/main/java/com/postlain/experience"
for filename in ("ExperienceFocus.java", "ExperienceLayout.java"):
    assert "PortableExperience." in (experience / filename).read_text(), filename
assert "implementation(project(\":platform-kmp-core\"))" in (ROOT / "platform/experience/build.gradle.kts").read_text()
assert (MODULE / "src/commonTest/kotlin/com/postlain/foundation/PortableExperienceTest.kt").is_file()
# Domain state, validation and OS-specific mappings must have explicit owners.
assert "PortableMigrations" in (ROOT / "platform/core/src/main/java/com/postlain/platform/StateMigrations.java").read_text()
assert "PortableCatalogStore" in (ROOT / "platform/core/src/main/java/com/postlain/kl7gpusystem/lingua/LinguaRuntime.java").read_text()
assert "PortablePreferenceCodec" in (ROOT / "platform/core/src/main/java/com/postlain/platform/ExperiencePreferences.java").read_text()
assert "PortableDomainValidation" in (ROOT / "platform/core/src/main/java/com/postlain/platform/FoundationOperations.java").read_text()
runtime=(ROOT / "platform/core/src/main/java/com/postlain/kl7gpusystem/corepro/CoreProRuntime.java").read_text()
adapter=(ROOT / "kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/corepro/AndroidUniversalPlatformHost.kt").read_text()
assert "projectModuleCapabilities" in runtime and "projectModuleCapabilities" in adapter
assert "android.home_role" not in runtime and "android.home_role" in adapter
for name in ("PortableMigrationTest.kt", "PortableCatalogStoreTest.kt","PortableDomainValidationTest.kt"):
    assert (MODULE / "src/commonTest/kotlin/com/postlain/foundation" / name).is_file(), name
# Android capability identifiers are Android host details, not portable core declarations.
assert not (ROOT / "platform/core/src/main/java/com/postlain/kl7gpusystem/corepro/CoreProCapabilities.kt").exists()
assert (ROOT / "kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/corepro/CoreProCapabilities.kt").is_file()
assert "PortableCatalogParser.parse" in (ROOT / "platform/core/src/main/java/com/postlain/platform/BundledCatalogs.java").read_text()
assert "PortableCloudPolicy.trustedOrigin" in (ROOT / "platform/core/src/main/java/com/postlain/platform/CloudBoundary.java").read_text()
assert (MODULE / "src/commonTest/kotlin/com/postlain/foundation/PortableCatalogParserTest.kt").is_file()
# Artifact reuse is opt-in: Android source builds must remain possible without CI artifacts.
for gradle_file in (
    ROOT / "kl7-gpu-system-app/modules/core/build.gradle.kts",
    ROOT / "platform/core/build.gradle.kts",
    ROOT / "platform/experience/build.gradle.kts",
):
    source = gradle_file.read_text()
    assert "POSTLAIN_PREBUILT_CORE_JAR" in source, gradle_file
    assert 'project(":platform-kmp-core")' in source, gradle_file
assert "POSTLAIN-Portable-Core-JVM" in WORKFLOW
assert "sha256sum --check --strict SHA256SUMS" in WORKFLOW
# Direct Gradle or bounded FORGE AutoRepair must preserve the same portable-Core input.
direct_gradle = '-PPOSTLAIN_PREBUILT_CORE_JAR="$POSTLAIN_PREBUILT_CORE_JAR"' in WORKFLOW
repair_source = (ROOT / "ci/forge/autorepair.py").read_text(encoding="utf-8")
repair_gradle = (
    'python3 ../ci/forge/autorepair.py --task gradle' in WORKFLOW
    and "'POSTLAIN_PREBUILT_CORE_JAR'" in repair_source
    and "f'-P{name}={os.environ[name]}'" in repair_source
    and "':app:assembleDebug'" in repair_source
)
assert direct_gradle or repair_gradle, "Missing portable Core argument in APK assembly"

print("POSTLAIN KMP commonMain + Android native consumer + CI contract PASS")

# CorePro host orchestration policy is compiled from commonMain and tested on both targets.
assert (MODULE / "src/commonMain/kotlin/com/postlain/foundation/PortableCoreOrchestration.kt").is_file()
assert (MODULE / "src/commonTest/kotlin/com/postlain/foundation/PortableCoreOrchestrationTest.kt").is_file()
assert "PortableCoreOrchestration" in runtime
assert ":platform-kmp-core:linuxX64Test" in WORKFLOW

# Java facade must delegate diagnostic presentation, preserving host-only probes.
assert "PortableCoreOrchestration.Diagnostic" in runtime
assert "PortableCoreOrchestration.diagnosticLines" in runtime
assert "String.format(" not in runtime
assert "java.util.Locale" not in runtime

# Single optional expect annotation preserves JVM static ABI; Native erases it.
interop=(MODULE/"src/commonMain/kotlin/com/postlain/foundation/PortableJvmInterop.kt").read_text()
jvm_interop=(MODULE/"src/jvmMain/kotlin/com/postlain/foundation/PortableJvmInterop.kt").read_text()
assert "@kotlin.OptionalExpectation" in interop and "expect annotation class JvmStatic" in interop
assert "actual typealias JvmStatic = kotlin.jvm.JvmStatic" in jvm_interop
assert "SecurityException(" not in (MODULE/"src/commonMain/kotlin/com/postlain/foundation/PortableFoundation.kt").read_text()
assert "throw new SecurityException" in (ROOT/"platform/core/src/main/java/com/postlain/platform/CloudBoundary.java").read_text()
