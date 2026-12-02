"""POSTLAIN binary Maven metadata guards for offline source-keyed assembly."""
import importlib.util
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location(
    "postlain_binary_repo", ROOT / "ci/forge/binary_repository.py"
)
BINARY = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(BINARY)


class BinaryMavenTests(unittest.TestCase):
    def test_generated_pom_has_maven_package_type_and_transitive_runtime(self):
        package = ("com.postlain.forge", "module-home", "a" * 64, "aar")
        dep = (("com.postlain.forge", "module-core", "b" * 64, "aar"), "runtime")
        doc = ET.fromstring(BINARY.pom_bytes(package, [dep]))
        ns = {"m": "http://maven.apache.org/POM/4.0.0"}
        self.assertEqual(doc.findtext("m:packaging", namespaces=ns), "aar")
        self.assertEqual(doc.findtext(".//m:dependency/m:type", namespaces=ns), "aar")
        self.assertEqual(doc.findtext(".//m:dependency/m:scope", namespaces=ns), "runtime")

    def test_external_android_dependency_does_not_force_jar_artifact(self):
        package = ("com.postlain.forge", "module-library", "a" * 64, "aar")
        dep = (("androidx.documentfile", "documentfile", "1.1.0", "jar"), "runtime")
        xml = ET.fromstring(BINARY.pom_bytes(package, [dep]))
        ns = {"m": "http://maven.apache.org/POM/4.0.0"}
        self.assertIsNone(xml.find(".//m:dependency/m:type", ns))
        self.assertEqual(xml.findtext(".//m:dependency/m:scope", namespaces=ns), "runtime")

    def test_platform_dependency_closure_changes_fingerprint(self):
        entries = [
            ("platform/kmp-core/src/commonMain/kotlin/PortablePolicy.kt", "blob:A"),
            ("platform/core/src/main/java/Bridge.java", "blob:B"),
        ]
        portable = BINARY.fingerprint_platform("platform-kmp-core", entries, {})
        bridge = BINARY.fingerprint_platform("platform-core", entries,
                                              {"platform-kmp-core": portable})
        changed = BINARY.fingerprint_platform("platform-core", entries,
                                               {"platform-kmp-core": "c" * 64})
        self.assertNotEqual(bridge, changed)

    def test_generator_never_includes_suspended_cinema(self):
        modules, coords = BINARY.coordinates()
        self.assertNotIn("cinema", modules)
        self.assertNotIn("cinema", coords)
        self.assertEqual(len(modules), 14)
        self.assertEqual(len(coords), 17)

    def test_feature_apis_are_directly_declared_by_consumers(self):
        root = ROOT / "kl7-gpu-system-app/modules"
        home = (root / "home/build.gradle.kts").read_text()
        library = (root / "library/build.gradle.kts").read_text()
        self.assertIn('implementation(project(":modules:ui"))', home)
        self.assertIn('implementation(project(":modules:updater"))', library)

    def test_prebuilt_core_is_compile_only_in_android_aars(self):
        for name in ("core", "ui"):
            gradle = (ROOT / f"kl7-gpu-system-app/modules/{name}/build.gradle.kts").read_text()
            self.assertIn("compileOnly(files(prebuiltPortableJar))", gradle)
            self.assertNotIn("api(files(prebuiltPortableJar))", gradle)
            self.assertNotIn("implementation(files(prebuiltPortableJar))", gradle)
        # The separately-versioned Maven JAR owns these classes at APK runtime.
        self.assertIn("platform-kmp-core", BINARY.JAR_MODULES)
        host = (ROOT / "kl7-gpu-system-app/modules/android-host/build.gradle.kts").read_text()
        self.assertIn("compileOnly(files(prebuiltPortableJar))", host)
        self.assertNotIn("implementation(files(prebuiltPortableJar))", host)

    def test_core_dependency_public_api_is_portable_only(self):
        source = (ROOT / "kl7-gpu-system-app/modules/core/build.gradle.kts").read_text()
        for name in ("boot", "background", "audio", "ui", "storage", "updater"):
            self.assertNotIn('project(":modules:' + name + '")', source)
        host = (ROOT / "kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.kt").read_text()
        self.assertIn("fun features():CoreFeaturePort", host)


if __name__ == "__main__":
    unittest.main()
