"""No Android feature implementation may compile into the CORE module."""
import unittest
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / "kl7-gpu-system-app"


class CoreFeaturePortTest(unittest.TestCase):
    def test_core_gradle_dependencies_never_point_outward(self):
        core = (BASE / "modules/core/build.gradle.kts").read_text()
        for name in ("boot", "background", "audio", "ui", "storage", "updater",
                     "home", "library", "system", "cinema", "android-host"):
            self.assertNotIn('project(":modules:' + name + '")', core)
        self.assertIn('api(project(":platform-core"))', core)

    def test_android_shell_uses_port(self):
        host = (BASE / "modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
        for forbidden in ("PostlainUpdater.", "PostlainStorage.", "WelcomeExperience.",
                          "PostlainModuleManager.", "new HomeAudio(", "new MainBackground(",
                          "GlassMotionView"):
            self.assertNotIn(forbidden, host)
        self.assertIn("CoreFeaturePort features()", host)
        self.assertTrue((BASE / "modules/android-host/src/main/java/com/postlain/kl7gpusystem/CoreFeaturePort.java").is_file())
        self.assertFalse((BASE / "modules/core/src/main/java/com/postlain/kl7gpusystem/CoreFeaturePort.java").exists())
        self.assertIn("mainBackground.view()", host)
        adapter = (BASE / "app/src/main/java/com/postlain/kl7gpusystem/AppFeaturePort.java").read_text()
        self.assertIn("implements CoreFeaturePort", adapter)
        self.assertIn("PostlainUpdater.init(host)", adapter)

    def test_foundation_utilities_own_sources_and_no_duplicate_classes(self):
        moves = [
            ("PostlainLogger.java", "core/src/main/java/com/postlain/kl7gpusystem/",
             "storage/src/main/java/com/postlain/kl7gpusystem/"),
            ("ConsoleTabTransition.java", "core/src/main/java/com/postlain/kl7gpusystem/",
             "ui/src/main/java/com/postlain/kl7gpusystem/"),
        ]
        for name, previous, current in moves:
            self.assertFalse((BASE / "modules" / previous / name).exists())
            self.assertTrue((BASE / "modules" / current / name).exists())
        self.assertFalse((BASE / "modules/core/src/main/java/com/postlain/kl7gpusystem/lingua/LinguaPackVerifier.java").exists())
        self.assertTrue((ROOT / "platform/core/src/main/java/com/postlain/kl7gpusystem/lingua/LinguaPackVerifier.java").is_file())
        storage = (BASE / "modules/storage/build.gradle.kts").read_text()
        self.assertIn('project(":modules:core")', storage)

    def test_cinema_remains_suspended(self):
        settings = (BASE / "settings.gradle.kts").read_text()
        self.assertNotIn('include(":modules:cinema")', settings)


if __name__ == "__main__":
    unittest.main()
