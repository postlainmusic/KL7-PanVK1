"""Offline fixtures: no Rockstar assets required."""
import tempfile
import unittest
from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
from postlain_analyzer import analyzer

class AnalyzerTests(unittest.TestCase):
    def test_incremental_deleted_and_unknown(self):
        with tempfile.TemporaryDirectory() as tmp:
            base=Path(tmp)
            root=base/"Games"/"GTAV"
            root.mkdir(parents=True)
            (root/"common.rpf").write_bytes(b"RPF7" + bytes(48))
            (root/"androida.rpf").write_bytes(b"????" + bytes(12))
            (root/"update").mkdir()
            (root/"update"/"update.rpf").write_bytes(b"RPF7" + bytes(48))
            db=base/"index.sqlite"
            report=base/"report.json"
            first=analyzer.index(root,db,report)
            self.assertEqual(first["filesIndexed"],3)
            self.assertEqual(first["signatures"]["RPF_UNRECOGNIZED"],1)
            second=analyzer.index(root,db,report)
            self.assertEqual(second["unchanged"],3)
            (root/"androida.rpf").unlink()
            third=analyzer.index(root,db,report,full_hash=True)
            self.assertEqual(third["filesIndexed"],2)
            self.assertEqual(third["scanMode"],"sha256")
            self.assertFalse(third["gameplayVerified"])
            self.assertTrue(report.is_file())
    def test_limit_preserves_previous_index(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)/"game"
            root.mkdir()
            for x in range(4):
                (root/f"{x}.dat").write_bytes(b"sample")
            report=Path(tmp)/"report.json"
            result=analyzer.index(root,Path(tmp)/"db.sqlite",report,max_files=2)
            self.assertFalse(result["completed"])
            self.assertEqual(result["filesIndexed"],2)
    def test_symlink_not_followed(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)/"game"
            root.mkdir()
            (root/"file.rpf").write_bytes(b"RPF7")
            (root/"loop").symlink_to(root, target_is_directory=True)
            result=analyzer.index(root,Path(tmp)/"db.sqlite",Path(tmp)/"r.json")
            self.assertEqual(result["filesIndexed"],1)
if __name__ == "__main__":
    unittest.main()
