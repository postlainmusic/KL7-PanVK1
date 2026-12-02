import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'ci/forge'))
from autorepair import GUARDS, approved_icon_patch, repair_guard, stale_java_path_patch


class AutoRepairTests(unittest.TestCase):
    def make_repo(self, directory, text):
        root = Path(directory)
        guard = root / GUARDS['lingua']
        guard.parent.mkdir(parents=True, exist_ok=True)
        guard.write_text(text, encoding='utf-8')
        kotlin = root / 'kl7-gpu-system-app/modules/android-host/src/main/java/X.kt'
        kotlin.parent.mkdir(parents=True, exist_ok=True)
        kotlin.write_text('class X\n', encoding='utf-8')
        return root, guard

    def test_repairs_and_retries_exact_stale_path(self):
        with tempfile.TemporaryDirectory() as d:
            source = "from pathlib import Path\nassert 'class X' in Path('kl7-gpu-system-app/modules/android-host/src/main/java/X.java').read_text()\n"
            root, guard = self.make_repo(d, source)
            metadata, rc = repair_guard(root, 'lingua', root / 'report.json')
            self.assertEqual(rc, 0)
            self.assertEqual(metadata['state'], 'REPAIRED_EPHEMERAL')
            self.assertEqual(metadata['attempts'], 2)
            self.assertFalse(metadata['release_eligible'])
            self.assertIn('X.kt', guard.read_text())
            self.assertTrue((root / 'report.json').exists())

    def test_failed_retry_reverts_original(self):
        with tempfile.TemporaryDirectory() as d:
            source = "from pathlib import Path\nassert 'not present' in Path('kl7-gpu-system-app/modules/android-host/src/main/java/X.java').read_text()\n"
            root, guard = self.make_repo(d, source)
            metadata, rc = repair_guard(root, 'lingua')
            self.assertNotEqual(rc, 0)
            self.assertEqual(metadata['state'], 'ROLLED_BACK')
            self.assertEqual(guard.read_text(), source)

    def test_unknown_failure_is_not_repaired(self):
        with tempfile.TemporaryDirectory() as d:
            root, guard = self.make_repo(d, 'raise RuntimeError("unknown")\n')
            metadata, rc = repair_guard(root, 'lingua')
            self.assertNotEqual(rc, 0)
            self.assertEqual(metadata['state'], 'UNSUPPORTED')
            self.assertIn('RuntimeError', guard.read_text())

    def test_rejects_traversal_and_unapproved_verifier(self):
        with tempfile.TemporaryDirectory() as d:
            root, guard = self.make_repo(d, 'pass\n')
            self.assertIsNone(stale_java_path_patch(root, guard,
                "FileNotFoundError: [Errno 2] No such file or directory: '../X.java'"))
            other = root / 'tools' / 'wrong.py'
            other.parent.mkdir()
            other.write_text('pass')
            self.assertIsNone(stale_java_path_patch(root, other,
                "FileNotFoundError: [Errno 2] No such file or directory: 'kl7-gpu-system-app/modules/android-host/src/main/java/X.java'"))

    def test_node_legacy_path_repair(self):
        with tempfile.TemporaryDirectory() as d:
            root, _ = self.make_repo(d, 'pass\n')
            guard = root / GUARDS['lingua_worker']
            guard.write_text(
                'import {readFileSync} from "node:fs";\n'
                'import assert from "node:assert/strict";\n'
                'assert.ok(readFileSync("kl7-gpu-system-app/modules/android-host/src/main/java/X.java","utf8").includes("class X"));\n',
                encoding='utf-8')
            metadata, rc = repair_guard(root, 'lingua_worker')
            self.assertEqual(rc, 0)
            self.assertEqual(metadata['state'], 'REPAIRED_EPHEMERAL')
            self.assertIn('X.kt', guard.read_text())

    def test_icon_is_strictly_scoped(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            icon = root / 'appicon/appicon.png'
            icon.parent.mkdir()
            icon.write_bytes(b'approved-fixture')
            message = 'AAPT: error: resource drawable/postlain_master (aka x) not found'
            proposed = approved_icon_patch(root, message)
            self.assertEqual(proposed[0], icon)
            self.assertIsNone(approved_icon_patch(root, 'missing drawable/something_else'))
            proposed[1].parent.mkdir(parents=True)
            proposed[1].write_bytes(b'existing')
            self.assertIsNone(approved_icon_patch(root, message))


if __name__ == '__main__':
    unittest.main()
