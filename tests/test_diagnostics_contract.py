"""Proof that public issue metadata cannot be mistaken for on-device qualification."""
import pathlib
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ci"))
from diagnostics_contract import validate_index
from sync_diagnostic_reports import sanitized


class DiagnosticIndexTests(unittest.TestCase):
    def test_sanitized_public_issue(self):
        result = sanitized([{
            "number": 25, "state": "open",
            "updated_at": "2026-12-01T11:00:00Z",
            "title": "POSTLAIN DIAG REPORT | CRASH | test",
            "body": "private game path and token", "device_uuid": "secret"
        }])
        self.assertTrue(validate_index(result))
        self.assertNotIn("device_verified", result)
        self.assertNotIn("private game path", str(result))
        self.assertEqual(result["reports"][0]["kind"], "crash")

    def test_reject_fabricated_device_verification(self):
        result = sanitized([])
        result["device_verified"] = True
        with self.assertRaises(ValueError):
            validate_index(result)

    def test_reject_public_secret_fields_and_invalid_url(self):
        result = sanitized([{
            "number": 25, "state": "open",
            "updated_at": "2026-12-01T11:00:00Z",
            "title": "POSTLAIN DIAG COMMAND | PING"}])
        result["commands"][0]["body"] = "private"
        with self.assertRaises(ValueError):
            validate_index(result)
        result["commands"][0].pop("body")
        result["commands"][0]["url"] = "https://attacker.example/25"
        with self.assertRaises(ValueError):
            validate_index(result)

    def test_reject_boolean_issue_id(self):
        result = sanitized([])
        result["commands"] = [{
            "issue": True, "state": "open", "updated_at": "2026-12-01T11:00:00Z",
            "url": "https://github.com/postlainmusic/KL7-PanVK1/issues/True"
        }]
        with self.assertRaises(ValueError):
            validate_index(result)


if __name__ == "__main__":
    unittest.main()
