import pathlib
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ci" / "forge"))
from sbom import dependencies, spdx
from report import compile_report


class ForgeEvidenceTest(unittest.TestCase):
    def test_gradle_dependencies_resolved(self):
        output = """
        debugRuntimeClasspath - Runtime classpath of compilation
        +--- androidx.media3:media3-ui:1.5.1
        |    \\--- androidx.core:core:1.12.0 -> 1.13.1
        \\--- androidx.lifecycle:lifecycle-runtime:2.8.3
        """
        deps = dependencies(output)
        self.assertIn(("androidx.core", "core", "1.13.1"), deps)
        self.assertIn(("androidx.media3", "media3-ui", "1.5.1"), deps)
        document = spdx(deps, "a" * 40, "0.7.123")
        self.assertEqual(document["spdxVersion"], "SPDX-2.3")
        self.assertEqual(len(document["packages"]), 4)

    def test_empty_inventory_is_not_fake_sbom(self):
        with self.assertRaises(ValueError):
            spdx([], "a" * 40, "0.7.123")

    def test_metrics_are_actual_not_fake_acceptance(self):
        report = compile_report([
            '{"stage":"android_compile","seconds":12.5,"exit_code":0}'
        ], {"shader_artifacts": "hit"}, "a" * 40, "123")
        self.assertEqual(report["measured_stages_total_seconds"], 12.5)
        self.assertEqual(report["device_test"], "NOT_RUN")
        self.assertEqual(report["cache"]["shader_artifacts"], "hit")
        with self.assertRaises(ValueError):
            compile_report(['{"stage":"x","seconds":-5,"exit_code":0}'], {}, "a"*40, "123")


if __name__ == "__main__":
    unittest.main()
