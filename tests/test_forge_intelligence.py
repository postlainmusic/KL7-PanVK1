import json
import subprocess
from pathlib import Path
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'ci' / 'forge'))
from intelligence import scan
from diagnostics import diagnose


class ForgeIntelligenceTests(unittest.TestCase):
    def fixture(self, root):
        res = root / 'kl7-gpu-system-app/app/src/main/res/drawable'
        res.mkdir(parents=True)
        (res / 'approved_logo.xml').write_text('<vector/>')
        manifest = root / 'kl7-gpu-system-app/app/src/main/AndroidManifest.xml'
        manifest.parent.mkdir(parents=True, exist_ok=True)
        manifest.write_text('<manifest><application android:icon="@drawable/missing_logo" '
                            'xmlns:android="http://schemas.android.com/apk/res/android"/></manifest>')
        return manifest

    def test_full_cache_incremental_and_delete(self):
        with tempfile.TemporaryDirectory() as t:
            root = Path(t)
            manifest = self.fixture(root)
            db = root / 'cache.sqlite'
            first = scan(root, db)
            self.assertEqual(first['analyzed_or_updated'], 2)
            self.assertEqual(first['findings'][0]['resource'], 'drawable/missing_logo')
            second = scan(root, db)
            self.assertEqual(second['analyzed_or_updated'], 0)
            self.assertEqual(second['cache_reused'], 2)
            manifest.write_text(manifest.read_text().replace('missing_logo', 'approved_logo'))
            changed = scan(root, db)
            self.assertEqual(changed['analyzed_or_updated'], 1)
            self.assertFalse(changed['findings'])
            (root / 'kl7-gpu-system-app/app/src/main/res/drawable/approved_logo.xml').unlink()
            deleted = scan(root, db)
            self.assertEqual(deleted['removed_count'], 1)
            self.assertEqual(deleted['findings'][0]['code'], 'ANDROID_RESOURCE_MISSING')

    def test_git_blob_cache_and_modified_worktree(self):
        with tempfile.TemporaryDirectory() as t:
            root = Path(t)
            manifest = self.fixture(root)
            subprocess.run(['git', 'init', '-q', str(root)], check=True)
            subprocess.run(['git', '-C', str(root), 'add', '.'], check=True)
            subprocess.run(['git', '-C', str(root), '-c', 'user.email=ci@example.invalid',
                            '-c', 'user.name=CI', 'commit', '-qm', 'fixture'], check=True)
            db = root / 'cache.sqlite'
            first = scan(root, db)
            self.assertEqual(first['analyzed_or_updated'], 2)
            self.assertEqual(scan(root, db)['cache_reused'], 2)
            manifest.write_text(manifest.read_text().replace('missing_logo', 'approved_logo'))
            changed = scan(root, db)
            self.assertEqual(changed['analyzed_or_updated'], 1)
            self.assertEqual(changed['finding_count'], 0)

    def test_diagnostics_group_and_redact(self):
        index = {'findings': [{'code': 'ANDROID_RESOURCE_MISSING', 'priority': 'P0',
                              'file': 'kl7-gpu-system-app/app/src/main/AndroidManifest.xml',
                              'resource': 'drawable/postlain_master', 'resolution': 'Restore icon'}]}
        log = 'ERROR: /home/runner/work/x/kl7-gpu-system-app/app/src/main/AndroidManifest.xml:35: AAPT: error: resource drawable/postlain_master (aka x:drawable/postlain_master) not found.\n'
        report = diagnose(log, 1, index)
        self.assertEqual(report['state'], 'FAIL')
        self.assertEqual(report['root_cause']['code'], 'AAPT_RESOURCE_MISSING')
        self.assertEqual(report['issue_count'], 1)
        self.assertNotIn('/home/runner', json.dumps(report))
        self.assertEqual(report['autofix'], 'NOT_APPLIED')
        self.assertEqual(diagnose('', 0)['state'], 'PASS')
        self.assertEqual(diagnose('unrecognized failure', 3)['state'], 'FAIL')


if __name__ == '__main__':
    unittest.main()
