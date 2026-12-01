"""Prevent suspended Cinema from leaking into the working Android APK."""
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


class CinemaSuspendedTests(unittest.TestCase):
    def test_lifecycle_is_suspended(self):
        data = json.loads((ROOT / "ci/forge/module_lifecycle.json").read_text())
        self.assertEqual(data["modules"]["cinema"], "SUSPENDED")

    def test_cinema_source_preserved_but_not_gradle_included(self):
        source = ROOT / "kl7-gpu-system-app/modules/cinema"
        self.assertTrue((source / "build.gradle.kts").is_file())
        settings = (ROOT / "kl7-gpu-system-app/settings.gradle.kts").read_text()
        self.assertNotIn('include(":modules:cinema")', settings)

    def test_apk_does_not_depend_on_cinema_engine_or_media_libraries(self):
        app = (ROOT / "kl7-gpu-system-app/app/build.gradle.kts").read_text()
        for forbidden in ('project(":modules:cinema")', "POSTLAIN_FROZEN_CINEMA_AAR",
                          "androidx.media3:", "libvlc-all"):
            self.assertNotIn(forbidden, app, forbidden)

    def test_shell_placeholder_is_kept_without_engine_calls(self):
        java = (ROOT / "kl7-gpu-system-app/app/src/main/java/com/postlain/"
                "kl7gpusystem/MainActivity.java").read_text()
        availability = (ROOT / "platform/core/src/main/java/com/postlain/"
                        "platform/CinemaAvailability.java").read_text()
        self.assertIn("CinemaAvailability.message(linguaLocaleTag())", java)
        self.assertIn("ENABLED=false", availability)
        self.assertIn("boolean cinemaPlayerActive() { return false; }", java)
        for forbidden in ("CinemaScreen.", "CinemaPlayer.", "CinemaWorkspace.",
                          "CinemaYouTube."):
            self.assertNotIn(forbidden, java)

    def test_forge_never_compiles_or_downloads_cinema(self):
        workflow = (ROOT / ".github/workflows/postlain-build.yml").read_text()
        self.assertNotIn(":modules:cinema:assembleDebug", workflow)
        self.assertNotIn("POSTLAIN_FROZEN_CINEMA_AAR", workflow)
        self.assertNotIn("CINEMA_LOCKED", workflow)
        self.assertIn("CINEMA_SUSPENDED", workflow)


if __name__ == "__main__":
    unittest.main()
