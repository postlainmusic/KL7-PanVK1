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
