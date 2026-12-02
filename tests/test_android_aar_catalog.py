"""Behavioral boundaries of the POSTLAIN FORGE Android AAR catalog."""
import importlib.util
import io
import tempfile
import unittest
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location(
    "android_aar_catalog", ROOT / "ci/forge/android_aar_catalog.py"
)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class AndroidAarCatalogTests(unittest.TestCase):
    def test_fingerprint_propagates_dependency_changes(self):
        graph = {
            "base": {"depends_on": []},
            "consumer": {"depends_on": ["base"]},
        }
        sources = [
            ("kl7-gpu-system-app/modules/base/build.gradle.kts", "100644 blob 123"),
            ("kl7-gpu-system-app/modules/consumer/build.gradle.kts", "100644 blob 456"),
        ]
        original = MODULE.source_fingerprints(graph, sources)
        changed = MODULE.source_fingerprints(graph, [
            (name, "100644 blob NEW" if "/base/" in name else blob)
            for name, blob in sources
        ])
        self.assertNotEqual(original["base"], changed["base"])
        self.assertNotEqual(original["consumer"], changed["consumer"])

    def test_fingerprint_is_stable_under_input_reordering(self):
        graph = {"one": {"depends_on": []}}
        entries = [
            ("platform/core/build.gradle.kts", "100644 blob a"),
            ("kl7-gpu-system-app/modules/one/build.gradle.kts", "100644 blob b"),
        ]
        self.assertEqual(MODULE.source_fingerprints(graph, entries),
                         MODULE.source_fingerprints(graph, list(reversed(entries))))

    def test_selective_rebuild_only_follows_active_dependencies(self):
        graph = {
            "base": {"depends_on": []},
            "consumer": {"depends_on": ["base"]},
            "unrelated": {"depends_on": []},
        }
        entries = [
            ("kl7-gpu-system-app/modules/" + name + "/build.gradle.kts", "blob:" + name)
            for name in graph
        ]
        before = MODULE.source_fingerprints(graph, entries)
        after = MODULE.source_fingerprints(graph, [
            (p, value + ":changed" if "/base/" in p else value)
            for p, value in entries
        ])
        baseline = {
            name: {"source_fingerprint": fingerprint,
                   "depends_on": sorted(graph[name]["depends_on"])}
            for name, fingerprint in before.items()
        }
        changed = MODULE.changed_modules(graph, after, baseline)
        self.assertEqual(changed, ["base", "consumer"])
        self.assertNotIn("unrelated", changed)

    def test_cinema_is_suspended_and_excluded_from_active_graph(self):
        self.assertEqual(MODULE.lifecycle_policy()["cinema"], "SUSPENDED")
        self.assertNotIn("cinema", MODULE.active_modules())
        active = MODULE.active_modules()
        self.assertEqual(len(active), 14)
        self.assertIn("android-host", active)
        for module in active.values():
            self.assertNotIn("cinema", module["depends_on"])

    def test_cinema_source_is_preserved_without_gradle_inclusion(self):
        self.assertFalse((ROOT / "kl7-gpu-system-app/modules/cinema/build.gradle.kts").exists())
        settings = (ROOT / "kl7-gpu-system-app/settings.gradle.kts").read_text()
        app = (ROOT / "kl7-gpu-system-app/app/build.gradle.kts").read_text()
        self.assertNotIn('include(":modules:cinema")', settings)
        self.assertNotIn('project(":modules:cinema")', app)

    def test_archive_is_validated_without_unpacking(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "safe.aar"
            jar = io.BytesIO()
            with zipfile.ZipFile(jar, "w") as nested:
                nested.writestr("com/postlain/kl7gpusystem/Safe.class", b"placeholder")
            with zipfile.ZipFile(path, "w") as archive:
                archive.writestr("AndroidManifest.xml", b"<manifest/>")
                archive.writestr("classes.jar", jar.getvalue())
            MODULE.validate_aar(path)

    def test_reject_portable_core_embedded_in_android_library(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "bundled-core.aar"
            jar = io.BytesIO()
            with zipfile.ZipFile(jar, "w") as nested:
                nested.writestr("com/postlain/foundation/PortableCorePolicy.class", b"class")
            with zipfile.ZipFile(path, "w") as archive:
                archive.writestr("AndroidManifest.xml", b"<manifest/>")
                archive.writestr("libs/portable-core.jar", jar.getvalue())
            with self.assertRaisesRegex(ValueError, "Portable KMP Core bundled"):
                MODULE.validate_aar(path)

    def test_reject_traversal_and_duplicate_entries(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "unsafe.aar"
            with zipfile.ZipFile(path, "w") as archive:
                archive.writestr("AndroidManifest.xml", b"<manifest/>")
                archive.writestr("../escape", b"bad")
            with self.assertRaises(ValueError):
                MODULE.validate_aar(path)
            with zipfile.ZipFile(path, "w") as archive:
                archive.writestr("AndroidManifest.xml", b"<manifest/>")
                archive.writestr("androidmanifest.xml", b"<manifest/>")
            with self.assertRaises(ValueError):
                MODULE.validate_aar(path)


if __name__ == "__main__":
    unittest.main()
