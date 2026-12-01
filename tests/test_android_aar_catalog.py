"""Behavioral boundaries of the POSTLAIN FORGE Android AAR catalog."""
import importlib.util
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

    def test_selective_rebuild_skips_unchanged_neighbors(self):
        graph = {
            "base": {"depends_on": []},
            "consumer": {"depends_on": ["base"]},
            "unrelated": {"depends_on": []},
            "cinema": {"depends_on": ["base"]},
        }
        entries = [
            ("kl7-gpu-system-app/modules/" + name + "/build.gradle.kts", "blob:" + name)
            for name in graph
        ]
        before = MODULE.source_fingerprints(graph, entries)
        modified = [
            (p, value + ":changed" if "/base/" in p else value)
            for p, value in entries
        ]
        after = MODULE.source_fingerprints(graph, modified)
        after["cinema"] = MODULE.FROZEN_CINEMA["source_fingerprint"]
        baseline = {
            name: {"source_fingerprint": fingerprint,
                   "depends_on": sorted(graph[name]["depends_on"])}
            for name, fingerprint in before.items()
        }
        changed = MODULE.changed_modules(graph, after, baseline)
        self.assertEqual(changed, ["base", "consumer"])
        self.assertNotIn("cinema", changed)
        self.assertNotIn("unrelated", changed)

    def test_frozen_cinema_rejects_unpinned_binary(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "cinema.aar"
            with zipfile.ZipFile(path, "w") as archive:
                archive.writestr("AndroidManifest.xml", b"<manifest/>")
                archive.writestr("classes.jar", b"not-frozen")
            with self.assertRaisesRegex(ValueError, "CINEMA_LOCKED"):
                MODULE.check_frozen_cinema_binary(path)

    def test_frozen_cinema_source_tree_guard(self):
        self.assertEqual(
            MODULE.check_frozen_cinema_source(),
            MODULE.FROZEN_CINEMA["source_tree"]
        )

    def test_archive_is_validated_without_unpacking(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "safe.aar"
            with zipfile.ZipFile(path, "w") as archive:
                archive.writestr("AndroidManifest.xml", b"<manifest/>")
                archive.writestr("classes.jar", b"placeholder")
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
