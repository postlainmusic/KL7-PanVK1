import pathlib
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ci" / "forge"))
from aggregate_run import aggregate, duration


class ForgeTimelineTest(unittest.TestCase):
    def test_elapsed_and_regression_are_measured(self):
        jobs = [
            {
                "name": "(ANDROID) Build, verify and package APK",
                "started_at": "2026-12-01T13:00:00Z",
                "completed_at": "2026-12-01T13:01:31Z",
                "conclusion": "success",
                "steps": [{
                    "name": "Build POSTLAIN Core APK",
                    "started_at": "2026-12-01T13:00:10Z",
                    "completed_at": "2026-12-01T13:01:00Z",
                    "conclusion": "success",
                }],
            },
            {"name": "(ANDROID) Diagnostics GitHub relay",
             "conclusion": "skipped", "steps": []},
        ]
        report = aggregate(jobs, "a" * 40, "123",
                           {"run_id": 1, "build_job_seconds": 101})
        self.assertEqual(report["jobs_completed"], 1)
        self.assertEqual(report["jobs_successful"], 1)
        self.assertEqual(report["measured_runner_seconds"], 91.0)
        self.assertEqual(report["jobs"][0]["steps"][0]["seconds"], 50.0)
        self.assertEqual(report["baseline_comparison"]["delta_seconds"], -10.0)
        self.assertEqual(report["baseline_comparison"]["acceptance"],
                         "NO_AUTOMATIC_PERFORMANCE_PASS")

    def test_invalid_and_negative_inputs_rejected(self):
        self.assertIsNone(duration("2026-12-01T01:00:01Z",
                                   "2026-12-01T01:00:00Z"))
        with self.assertRaises(ValueError):
            aggregate([], "no-sha", "not-an-id")


if __name__ == "__main__":
    unittest.main()
