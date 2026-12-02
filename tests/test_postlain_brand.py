import importlib.util
import tempfile
import unittest
from pathlib import Path

SPEC = importlib.util.spec_from_file_location("verify_postlain_brand", Path(__file__).resolve().parents[1] / "ci/verify_postlain_brand.py")
module = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(module)


class BrandContractTests(unittest.TestCase):
    def test_master_and_manifest_are_locked(self):
        module.verify()

    def test_system_and_in_app_splash_share_approved_brand(self):
        module.verify()
        styles = module.STYLES.read_text(encoding="utf-8")
        boot = module.BOOT.read_text(encoding="utf-8")
        self.assertIn("@drawable/postlain_master", styles)
        self.assertIn("#FFFFFF", styles)
        self.assertIn('android:windowSplashScreenBackground">#FFFFFF', styles)
        self.assertIn('android:windowSplashScreenIconBackgroundColor">#FFFFFF', styles)
        self.assertNotIn("ic_postlain_launcher", styles)
        self.assertIn("setBackgroundColor(0xff02050c.toInt())", boot)
        self.assertNotIn("setBackgroundColor(Color.WHITE)", boot)
        self.assertFalse(module.LEGACY_ICON.exists())

    def test_rejects_blue_purple_system_splash(self):
        original = module.STYLES
        with tempfile.TemporaryDirectory() as tmp:
            try:
                module.STYLES = Path(tmp) / "styles.xml"
                module.STYLES.write_text(original.read_text(encoding="utf-8").replace(
                    "@drawable/postlain_master", "@drawable/ic_postlain_launcher"
                ), encoding="utf-8")
                with self.assertRaisesRegex(ValueError, "Android splash must use approved"):
                    module.verify()
            finally:
                module.STYLES = original

    def test_staged_icon_must_match_master(self):
        original = module.PACKAGED
        with tempfile.TemporaryDirectory() as tmp:
            try:
                module.PACKAGED = Path(tmp) / "postlain_master.png"
                module.PACKAGED.write_bytes(module.MASTER.read_bytes())
                module.verify(require_staged=True)
                module.PACKAGED.write_bytes(b"wrong icon")
                with self.assertRaisesRegex(ValueError, "does not match"):
                    module.verify(require_staged=True)
            finally:
                module.PACKAGED = original


if __name__ == "__main__":
    unittest.main()
