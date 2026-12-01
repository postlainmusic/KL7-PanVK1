import hashlib
import json
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "ci" / "modular"))
from package_module import package


class ModulePackagingTest(unittest.TestCase):
    def test_single_signed_distribution_payload(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            source = root / "rules.json"
            source.write_text('{"signatureVersion":1}', encoding="utf-8")
            artifact, release = package("analyzer-rules", "1.0.12", "data", source, root / "out", "Recognition rules")
            with zipfile.ZipFile(artifact) as archive:
                self.assertEqual(archive.namelist(), ["module.json", "payload/data.json"])
                meta = json.loads(archive.read("module.json"))
                self.assertEqual(meta["id"], "analyzer-rules")
                self.assertEqual(meta["version"], "1.0.12")
                self.assertEqual(meta["payloadSha256"], hashlib.sha256(source.read_bytes()).hexdigest())
            self.assertEqual(release["sha256"], hashlib.sha256(artifact.read_bytes()).hexdigest())
            self.assertTrue((root / "out" / "analyzer-rules-1.0.12.json").is_file())

    def test_panvk_metadata(self):
        with tempfile.TemporaryDirectory() as temp:
            source = Path(temp) / "libvulkan_panfrost.so"
            source.write_bytes(b"ELF fixture only")
            artifact, release = package("panvk-kl7", "1.0.99", "driver", source, Path(temp) / "out", "Hardware")
            with zipfile.ZipFile(artifact) as archive:
                internal = json.loads(archive.read("module.json"))
            self.assertEqual(internal["hardware"], release["hardware"])
            self.assertEqual(internal["hardware"]["gpuId"], "0x90930010")

    def test_invalid_id_rejected(self):
        with tempfile.TemporaryDirectory() as temp:
            source = Path(temp) / "data.json"
            source.write_text("{}")
            with self.assertRaises(ValueError):
                package("../invalid", "1.0.0", "data", source, Path(temp), "test")


if __name__ == "__main__":
    unittest.main()
