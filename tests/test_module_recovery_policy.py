"""Source guard for retaining the previous active POSTLAIN module.

This check is not a physical-device rollback qualification.
"""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
MANAGER = ROOT / "kl7-gpu-system-app/modules/updater/src/main/java/com/postlain/kl7gpusystem/PostlainModuleManager.java"


class ModuleRecoveryPolicyTest(unittest.TestCase):
    def test_previous_payload_survives_activation_cleanup(self):
        source = MANAGER.read_text(encoding="utf-8")
        begin = source.index("private static void install(")
        end = source.index("public static JSONObject dataModule(", begin)
        install = source[begin:end]
        self.assertIn("previous=all.optJSONObject(id)", install)
        self.assertIn('dir.getAbsolutePath().equals(previous.optString("path",""))', install)
        self.assertIn('dir.getName().endsWith(".candidate")', install)
        self.assertNotIn("dir.isDirectory()&&dir.getName().startsWith(id+\"-\")&&!dir.equals(active)", install)

    def test_previous_registry_is_read_before_modification(self):
        source = MANAGER.read_text(encoding="utf-8")
        begin = source.index("private static void install(")
        end = source.index("public static JSONObject dataModule(", begin)
        install = source[begin:end]
        self.assertLess(install.index("previous=all.optJSONObject(id)"), install.index("all.put(id,value)"))


if __name__ == "__main__":
    unittest.main()
