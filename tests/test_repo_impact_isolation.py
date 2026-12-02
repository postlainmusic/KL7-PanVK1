"""Regression tests for precise, fail-closed module impact planning."""
import importlib.util
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("postlain_repo_intelligence", ROOT / "tools/repo_intelligence.py")
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class ImpactIsolationTest(unittest.TestCase):
    def setUp(self):
        self.graph = {
            "core": {"depends_on": [], "platform_deps": ["platform-core", "platform-kmp-core"]},
            "ui": {"depends_on": [], "platform_deps": ["platform-experience"]},
            "home": {"depends_on": ["ui", "core"], "platform_deps": []},
            "isolated": {"depends_on": [], "platform_deps": []},
        }

    def test_platform_bridge_impacts_only_its_consumers(self):
        changed = module.impacted_modules(self.graph, ["platform/core/src/main/java/Api.java"])
        self.assertEqual(changed, ["core", "home"])

    def test_kmp_change_includes_jvm_bridges_and_dependents(self):
        changed = module.impacted_modules(self.graph, ["platform/kmp-core/src/commonMain/kotlin/Core.kt"])
        self.assertEqual(changed, ["core", "home", "ui"])

    def test_feature_change_only_its_reverse_closure(self):
        changed = module.impacted_modules(self.graph, ["kl7-gpu-system-app/modules/ui/src/main/java/View.kt"])
        self.assertEqual(changed, ["home", "ui"])

    def test_root_gradle_change_invalidates_everything(self):
        changed = module.impacted_modules(self.graph, ["kl7-gpu-system-app/settings.gradle.kts"])
        self.assertEqual(changed, sorted(self.graph))

    def test_unrelated_change_skips_all_modules(self):
        self.assertEqual(module.impacted_modules(self.graph, ["README.md"]), [])

    def test_current_gradle_graph_has_no_cycles(self):
        topology = module.analyze()
        self.assertEqual(topology["module_count"], 14)
        self.assertEqual(len(topology["dependency_order"]), 14)


if __name__ == "__main__":
    unittest.main()
