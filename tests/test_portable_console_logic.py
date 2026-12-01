"""Regression guard for portable Home, Library and System decisions."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
KMP = ROOT / "platform/kmp-core/src/commonMain/kotlin/com/postlain/foundation/PortableConsoleLogic.kt"
BASE = ROOT / "kl7-gpu-system-app/modules"

class PortableConsoleLogicBoundary(unittest.TestCase):
    def test_portable_logic_is_android_free_and_has_java_callers(self):
        code = KMP.read_text()
        for bad in ("import android.", "import java.", "android.view.", "SharedPreferences", "ResolveInfo"):
            self.assertNotIn(bad, code)
        consumers = {
            "home": ("HomeScreen.java", "PortableConsoleHome.initialIndex"),
            "library": ("LibraryScreen.java", "PortableConsoleLibrary.selectIndices"),
            "system": ("SystemScreen.java", "PortableConsoleSystem.safeCategory"),
        }
        for module, (filename, symbol) in consumers.items():
            source = (BASE / module / "src/main/java/com/postlain/kl7gpusystem" / filename).read_text()
            self.assertIn(symbol, source)

    def test_prebuilt_kmp_is_compile_only_in_feature_aars(self):
        for module in ("home", "library", "system"):
            gradle = (BASE / module / "build.gradle.kts").read_text()
            self.assertIn('POSTLAIN_PREBUILT_CORE_JAR', gradle)
            self.assertIn('compileOnly(files(prebuiltPortableJar))', gradle)
            self.assertNotIn('implementation(files(prebuiltPortableJar))', gradle)

    def test_only_adapter_reads_package_labels_and_preferences(self):
        library = (BASE / "library/src/main/java/com/postlain/kl7gpusystem/LibraryScreen.java").read_text()
        home = (BASE / "home/src/main/java/com/postlain/kl7gpusystem/HomeScreen.java").read_text()
        self.assertIn("Locale.ROOT", library)
        self.assertIn("visibleGames.add(games.get(index))", library)
        self.assertIn('getLong("played_"+game.activityInfo.packageName,0)', library)
        self.assertIn('"focused_game"', home)
        self.assertIn("ExperienceFocus.edgeFirst", home)

if __name__ == "__main__":
    unittest.main()
