import importlib.util
from pathlib import Path
import tempfile
import unittest
import zipfile

SCRIPT = Path(__file__).parents[1] / "build_apk.py"
spec = importlib.util.spec_from_file_location("build_apk", SCRIPT)
build = importlib.util.module_from_spec(spec)
spec.loader.exec_module(build)


class AndroidBuildDoctorTests(unittest.TestCase):
    def test_missing_sdk_and_gradle_are_explicit(self):
        with tempfile.TemporaryDirectory() as path:
            root = Path(path)
            report = build.inspect(root, root, environ={}, which=lambda _: None)
            self.assertFalse(report["ready"])
            self.assertTrue(any("Gradle" in e for e in report["problems"]))
            self.assertTrue(any("ANDROID_HOME" in e for e in report["problems"]))

    def test_local_properties_sdk_fallback(self):
        with tempfile.TemporaryDirectory() as path:
            directory = Path(path)
            (directory / "local.properties").write_text("sdk.dir=/opt/Android/Sdk\n", encoding="utf-8")
            self.assertEqual(build.locate_sdk({}, directory), Path("/opt/Android/Sdk"))

    def test_gradle_on_path(self):
        with tempfile.TemporaryDirectory() as path:
            self.assertEqual(build.locate_gradle(Path(path), which=lambda name: "/bin/gradle"), ["/bin/gradle"])

    def test_missing_apk_fails(self):
        with tempfile.TemporaryDirectory() as path:
            with self.assertRaisesRegex(ValueError, "not generated"):
                build.validate_apk(Path(path) / "absent.apk")

    def test_bad_zip_fails(self):
        with tempfile.TemporaryDirectory() as path:
            apk = Path(path) / "bad.apk"
            apk.write_bytes(b"not a zip")
            with self.assertRaisesRegex(ValueError, "Invalid ZIP"):
                build.validate_apk(apk)

    def test_missing_native_library_fails(self):
        with tempfile.TemporaryDirectory() as path:
            apk = Path(path) / "bad.apk"
            with zipfile.ZipFile(apk, "w") as z:
                z.writestr("AndroidManifest.xml", b"manifest")
                z.writestr("classes.dex", b"dex")
                z.writestr("res/drawable-nodpi/postlain_icon.png", b"icon")
            with self.assertRaisesRegex(ValueError, "libpostlain_android.so"):
                build.validate_apk(apk)

    def test_apk_validation_returns_real_sha256(self):
        with tempfile.TemporaryDirectory() as path:
            apk = Path(path) / "app.apk"
            with zipfile.ZipFile(apk, "w") as z:
                for name in ("AndroidManifest.xml", "classes.dex", "lib/arm64-v8a/libpostlain_android.so",
                             "res/drawable-nodpi/postlain_icon.png"):
                    z.writestr(name, b"test")
            report = build.validate_apk(apk)
            self.assertEqual(report["bytes"], apk.stat().st_size)
            self.assertEqual(len(report["sha256"]), 64)


if __name__ == "__main__":
    unittest.main()
