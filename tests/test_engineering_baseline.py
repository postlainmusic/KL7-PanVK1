"""Behavioral negative cases for selective build and dependency impact."""
import pathlib
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ci/modular"))
sys.path.insert(0, str(ROOT / "tools"))
from detect_changes import classify
from repo_intelligence import dependency_graph, impacted_modules


class EngineeringBaselineTest(unittest.TestCase):
    def test_rules_only_does_not_build_apk_or_modules(self):
        path = "docs/rules/TESTING.md"
        plan = classify([path], [path], "a", "b")
        self.assertFalse(any(plan[k] for k in ("apk", "driver", "analyzer", "lingua", "theme")))

    def test_no_remote_baseline_blocks_publication(self):
        plan = classify(["platform/core/X.java"], ["src/vulkan/X.c"], None, None)
        self.assertTrue(plan["apk"])
        self.assertTrue(plan["driver"])
        self.assertFalse(plan["apk_publish_ok"])
        self.assertFalse(plan["module_publish_ok"])

    def test_english_vietnamese_independent_packaging(self):
        path = "kl7-gpu-system-app/app/src/main/assets/lingua/vi.json"
        plan = classify([path], [path], "a", "b")
        self.assertFalse(plan["apk"])
        self.assertEqual(plan["locales"], ["vi"])
        self.assertTrue(plan["lingua"])

    def test_dependency_graph_and_negative_cycle(self):
        modules = {"core": {"depends_on": [], "platform_deps": ["platform-core"]},
                   "cinema": {"depends_on": ["core"], "platform_deps": []},
                   "ui": {"depends_on": ["cinema"], "platform_deps": []},
                   "home": {"depends_on": ["core"], "platform_deps": []}}
        order, reverse = dependency_graph(modules)
        self.assertLess(order.index("core"), order.index("ui"))
        self.assertEqual(reverse["core"], ["cinema", "home"])
        self.assertEqual(impacted_modules(modules, [
            "kl7-gpu-system-app/modules/cinema/src/main/java/Test.java"]), ["cinema", "ui"])
        self.assertEqual(impacted_modules(modules, ["platform/core/X.java"]),
                         ["cinema", "core", "home", "ui"])
        modules["core"]["depends_on"] = ["ui"]
        with self.assertRaises(ValueError):
            dependency_graph(modules)


if __name__ == "__main__":
    unittest.main()
