import pathlib
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ci" / "modular"))
from detect_changes import (
    MISSING, MODULE_PATTERNS, affects_apk, changed, classify,
    source_fingerprint, transitive_dependents,
)


def choice(apk=(), modules=(), per_module=None, apk_base="a", module_base="b",
           event="push", ref="refs/heads/postlain-console-v4"):
    return classify(list(apk), list(modules), apk_base, module_base, event, ref,
                    per_module_files=per_module)


class ForgePlannerTest(unittest.TestCase):
    def test_documentation_and_diagnostics_are_no_build(self):
        for path in (
            "README.md", "docs/rules/BUILD.md", "diagnostics/reports/latest.json",
            "ci/sync_diagnostic_reports.py",
        ):
            plan = choice([path], [path])
            self.assertFalse(any(plan[key] for key in
                ("apk", "driver", "analyzer", "lingua", "theme")), path)

    def test_just_tests_are_not_apk(self):
        p = choice(["tests/test_forge_planner.py"], ["tests/test_forge_planner.py"])
        self.assertFalse(p["apk"])
        self.assertFalse(p["lingua"])

    def test_locale_does_not_repackage_apk(self):
        path = "kl7-gpu-system-app/app/src/main/assets/lingua/system/vi.json"
        p = choice([path], [path])
        self.assertFalse(p["apk"])
        self.assertEqual(p["locales"], ["vi"])
        self.assertFalse(p["driver"])

    def test_module_isolation_and_unpublished_per_module_recovery(self):
        per = {k: [] for k in MODULE_PATTERNS}
        per["lingua-en"] = ["kl7-gpu-system-app/app/src/main/assets/lingua/en.json"]
        p = choice(per_module=per)
        self.assertEqual(p["changed_modules"], ["lingua-en"])
        self.assertFalse(p["apk"])
        per["theme-postlain"] = [MISSING]
        p = choice(per_module=per)
        self.assertEqual(p["changed_modules"], ["lingua-en", "theme-postlain"])

    def test_experience_data_skips_apk(self):
        path = "ci/modular/experience_postlain.json"
        p = choice([path], [path])
        self.assertFalse(p["apk"])
        self.assertTrue(p["experience"])
        self.assertEqual(p["changed_modules"], ["experience-postlain"])

    def test_kmp_core_changes_require_apk(self):
        path = "platform/kmp-core/src/commonMain/kotlin/com/postlain/foundation/PortableCorePolicy.kt"
        p = choice([path], [path])
        self.assertTrue(p["apk"])
        self.assertFalse(p["experience"])

    def test_experience_native_code_requires_apk(self):
        path = "kl7-gpu-system-app/modules/core/src/main/java/ExperienceConfig.java"
        p = choice([path], [path])
        self.assertTrue(p["apk"])
        self.assertFalse(p["experience"])

    def test_driver_changes_are_not_apk_changes(self):
        p = choice(["src/panfrost/vulkan/demo.c"], ["src/panfrost/vulkan/demo.c"])
        self.assertTrue(p["driver"])
        self.assertFalse(p["apk"])

    def test_app_and_core_changes_invalidate_apk(self):
        for path in (
            "kl7-gpu-system-app/modules/home/src/main/java/Screen.java",
            "kl7-gpu-system-app/shaders/kl7_scene.vert",
            "platform/core/src/main/java/Core.java",
            ".github/workflows/postlain-build.yml",
        ):
            self.assertTrue(choice([path], [path])["apk"], path)

    def test_unknown_baseline_cannot_publish(self):
        p = choice([MISSING], [MISSING], apk_base=None, module_base=None)
        self.assertTrue(p["apk"])
        self.assertEqual(set(p["changed_modules"]), set(MODULE_PATTERNS))
        self.assertFalse(p["apk_publish_ok"])
        self.assertFalse(p["module_publish_ok"])

    def test_manual_explicit_force_all(self):
        p = choice(event="workflow_dispatch")
        self.assertTrue(p["apk"])
        self.assertEqual(set(p["changed_modules"]), set(MODULE_PATTERNS))

    def test_scheduled_full_qualification(self):
        p = choice(event="schedule")
        self.assertTrue(p["apk"])
        self.assertEqual(set(p["changed_modules"]), set(MODULE_PATTERNS))

    def test_android_real_gradle_reverse_impact(self):
        from detect_changes import android_impact
        impact = android_impact([
            "kl7-gpu-system-app/modules/home/src/main/java/HomeScreen.java"
        ])
        self.assertIn("home", impact["modules"])
        self.assertGreater(impact["module_count"], 10)
        self.assertEqual(impact["graph_source"], "real_gradle_project_edges_and_forge_lifecycle")
        self.assertEqual(impact["suspended"], ["cinema"])
        self.assertNotIn("cinema", impact["modules"])

    def test_transitive_dependencies_and_unknown_edge(self):
        graph = {"core": (), "runtime": ("core",), "frontend": ("runtime",)}
        self.assertEqual(transitive_dependents(graph, {"core"}),
                         {"core", "runtime", "frontend"})
        with self.assertRaises(ValueError):
            transitive_dependents({"a": ("absent",)}, {"a"})

    def test_fingerprint_changes_by_blob_object_and_path(self):
        base = [("ci/modular/analyzer_rules.json", "100644 blob " + "a" * 40)]
        same = base + [("docs/README.md", "100644 blob " + "e" * 40)]
        modified = [("ci/modular/analyzer_rules.json", "100644 blob " + "b" * 40)]
        self.assertEqual(source_fingerprint("analyzer-rules", base),
                         source_fingerprint("analyzer-rules", same))
        self.assertNotEqual(source_fingerprint("analyzer-rules", base),
                            source_fingerprint("analyzer-rules", modified))
        with self.assertRaises(ValueError):
            source_fingerprint("../traversal", base)

    def test_baseline_invalidated_by_removed_file(self):
        self.assertTrue(affects_apk(["kl7-gpu-system-app/app/src/main/java/Gone.java"]))


if __name__ == "__main__":
    unittest.main()
