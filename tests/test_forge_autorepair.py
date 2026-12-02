import sys
import os
from unittest.mock import patch
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'ci/forge'))
from autorepair import GUARDS, approved_icon_patch, repair_guard, stale_java_path_patch, gradle_command
from repair_intelligence import RepairMemory, plan, signature


class AutoRepairTests(unittest.TestCase):
    def test_gradle_assemble_does_not_repeat_dependency_inventory(self):
        names = ('POSTLAIN_PREBUILT_CORE_JAR', 'POSTLAIN_FORGE_MAVEN_REPO',
                 'POSTLAIN_FORGE_COORDINATES', 'APP_VERSION_CODE', 'APP_VERSION_NAME')
        with patch.dict(os.environ, {name: 'test-value' for name in names}):
            command = gradle_command(Path('/tmp/postlain-test'))
        self.assertEqual(command[-1], ':app:assembleDebug')
        self.assertNotIn(':app:dependencies', command)
        self.assertIn('--configuration-cache', command)
        self.assertIn('--build-cache', command)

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

    def test_node_failure_classification_and_retry_memory(self):
        sample = ("Error: ENOENT: no such file or directory, open "
                  "'kl7-gpu-system-app/modules/android-host/src/main/java/X.java'")
        finding = plan(sample, 1, 'lingua_worker')
        self.assertEqual(finding['category'], 'SOURCE_MIGRATION')
        self.assertEqual(finding['root_code'], 'NODE_MISSING_FILE')
        with tempfile.TemporaryDirectory() as d:
            memory = RepairMemory(Path(d) / 'memory.sqlite3')
            key = signature('lingua_worker', 'STALE_JAVA_READ_PATH', b'fixture', finding)
            self.assertIsNone(memory.previous(key))
            memory.record(key, 'STALE_JAVA_READ_PATH', 'ROLLED_BACK')
            self.assertEqual(memory.previous(key)['outcome'], 'ROLLED_BACK')
            self.assertEqual(memory.previous(key)['observations'], 1)
            memory.close()

    def test_memory_rejects_bad_signature_and_outcome(self):
        with tempfile.TemporaryDirectory() as d:
            memory = RepairMemory(Path(d) / 'memory.sqlite3')
            with self.assertRaises(ValueError):
                memory.record('unsafe', 'rule', 'PASS')
            with self.assertRaises(ValueError):
                memory.record('a' * 64, 'rule', 'DECEPTIVE_PASS')
            memory.close()

    def test_classifies_compiler_and_affected_module(self):
        log = ('e: kl7-gpu-system-app/modules/home/src/main/java/Widget.kt:8:4: '
               'Unresolved reference: legacyValue')
        index = {'graph': {'reverse_dependencies': {'home': ['android-host'],
                                                    'android-host': ['app']}}}
        finding = plan(log, 1, 'gradle', index)
        self.assertEqual(finding['category'], 'KOTLIN_API')
        self.assertEqual(finding['affected_modules'], ['android-host', 'app', 'home'])
        self.assertFalse(finding['automatic_patch_allowed'])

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
