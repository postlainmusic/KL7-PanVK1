import copy
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from distribution.release_manifest import create, verify
from distribution.retention_plan import plan

SHA = "0123456789abcdef0123456789abcdef01234567"

class DistributionTests(unittest.TestCase):
    def test_preview_manifest_matches_bytes_and_rejects_mutation(self):
        with TemporaryDirectory() as d:
            apk = Path(d) / "postlain-android-dev-arm64.apk"
            apk.write_bytes(b"POSTLAIN-fixture-" * 100)
            tag = "postlain-dev-" + SHA[:12]
            m = create(apk, SHA, tag)
            self.assertTrue(verify(apk, m))
            self.assertEqual(m["signing"], "debug")
            self.assertFalse(m["device_validated"])
            apk.write_bytes(b"ALTERED" * 300)
            with self.assertRaises(ValueError):
                verify(apk, m)
            with self.assertRaises(ValueError):
                create(apk, SHA, "postlain-dev-ffffffffffff")

    def test_retention_protects_two_stables_and_caps_12(self):
        records = [{"platform": "android", "key": f"a{i}", "channel": "stable" if i in (1, 2, 3) else "preview", "published_at": f"2026-12-{i:02}"} for i in range(1, 17)]
        p = plan(records)["android"]
        self.assertEqual(len(p["keep"]), 12)
        self.assertEqual(len(p["delete_candidates"]), 4)
        self.assertEqual(p["protected_stable"], ["a3", "a2"])
        self.assertIn("a2", p["keep"])
        self.assertNotIn("a1", p["keep"])

    def test_retention_rejects_conflict(self):
        with self.assertRaises(ValueError):
            plan([{"platform": "android", "key": "a", "channel": "stable", "published_at": "x"}] * 2)

if __name__ == "__main__":
    unittest.main()
