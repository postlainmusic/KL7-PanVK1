"""Tests for the smart build planner, including conservative dependency closure."""
import importlib.util
import unittest
from pathlib import Path

MODULE = Path(__file__).resolve().parents[2] / "tools/automation/ci_plan.py"
spec = importlib.util.spec_from_file_location("postlain_ci_plan", MODULE)
ci = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ci)


class CIPlanTests(unittest.TestCase):
    def test_component_dependency_closure(self):
        self.assertEqual(ci.plan_files(["experience/src/experience.cpp"])["components"], ["experience", "technology_bridge", "composition"])
        self.assertEqual(ci.plan_files(["platform/src/platform_runtime.cpp"])["components"], ["platform", "experience", "technology_bridge", "composition"])
        self.assertEqual(ci.plan_files(["controllers/master/src/controller.cpp"])["components"], ["controllers", "platform", "experience", "technology_bridge", "composition"])
        self.assertEqual(ci.plan_files(["foundation/src/foundation.cpp"])["components"], list(ci.COMPONENTS))

    def test_ee_layered_selective_rebuild(self):
        self.assertEqual(ci.plan_files(["experience/composition/src/renderer.cpp"])["components"], ["composition"])
        self.assertEqual(ci.plan_files(["experience/bridge/src/android_gpu.cpp"])["components"], ["technology_bridge", "composition"])
        names, tests = ci.test_targets(Path(__file__).resolve().parents[2], ["composition"])
        self.assertEqual(names, ["postlain_composition_peak_contract_test"])
        self.assertEqual(tests, ["postlain_composition_peak_contract_test"])

    def test_docs_do_not_rebuild_native(self):
        self.assertFalse(ci.plan_files(["docs/PHD.md", "README.md"])["native"])
        self.assertEqual(ci.plan_files([".github/workflows/build_apk.yml"])["components"], list(ci.COMPONENTS))

    def test_unknown_or_shared_path_fails_closed(self):
        self.assertEqual(ci.plan_files(["contracts/modules/example.h"])["components"], list(ci.COMPONENTS))
        self.assertEqual(ci.plan_files(["unexpected/native.cpp"])["components"], list(ci.COMPONENTS))

    def test_force_full_and_registered_tests(self):
        self.assertEqual(ci.plan_files([], force_all=True)["components"], list(ci.COMPONENTS))
        binaries, tests = ci.test_targets(Path(__file__).resolve().parents[2], ["experience"])
        self.assertIn("postlain_experience_abi_test", tests)
        self.assertIn("postlain_experience_stress_test", binaries)
        regex = "^(" + "|".join(tests) + ")$"
        self.assertFalse(regex.startswith("^(?:"))

    def test_empty_changes(self):
        self.assertEqual(ci.plan_files([])["components"], [])


if __name__ == "__main__":
    unittest.main()
