"""Offline behavioral tests for PAMA guard + command timing diagnostics."""
from pathlib import Path
from tempfile import TemporaryDirectory
import json
import subprocess
import sys
import unittest

ROOT = Path(__file__).resolve().parents[2]
GUARD = ROOT / 'tools' / 'automation' / 'dependency_guard.py'
PROBE = ROOT / 'tools' / 'diagnostics' / 'build_probe.py'

class ToolingTests(unittest.TestCase):
    def run_guard(self, files: dict[str, str]):
        with TemporaryDirectory() as tmp:
            base = Path(tmp)
            for name, content in files.items():
                f = base / name
                f.parent.mkdir(parents=True, exist_ok=True)
                f.write_text(content, encoding='utf-8')
            return subprocess.run([sys.executable, str(GUARD), '--repo', str(base), '--json'], capture_output=True, text=True)

    def test_allowed_dependency(self):
        p = self.run_guard({'modules/features/gaming/src/game.cpp': '#include "contracts/modules/interface.h"\n'})
        self.assertEqual(p.returncode, 0, p.stderr)
        self.assertEqual(json.loads(p.stdout)['source_files_scanned'], 1)

    def test_upward_dependency_rejected(self):
        p = self.run_guard({'foundation/memory/arena.cpp': '#include "products/launcher/home/view.hpp"\n'})
        self.assertEqual(p.returncode, 1)
        self.assertEqual(json.loads(p.stdout)['issues'][0]['kind'], 'layer_violation')

    def test_cycle_rejected(self):
        p = self.run_guard({'services/networking/a.cpp': '#include "services/data/cache/b.h"\n', 'services/data/cache/b.cpp': '#include "services/networking/a.h"\n'})
        self.assertEqual(p.returncode, 1)
        self.assertTrue(any(e['kind'] == 'dependency_cycle' for e in json.loads(p.stdout)['issues']))

    def test_empty_baseline_is_not_implementation(self):
        p = self.run_guard({})
        self.assertEqual(p.returncode, 0)
        self.assertEqual(json.loads(p.stdout)['source_files_scanned'], 0)

    def test_build_probe_records_real_success(self):
        with TemporaryDirectory() as tmp:
            output = Path(tmp) / 'data.json'
            p = subprocess.run([sys.executable, str(PROBE), '--label', 'smoke', '--out', str(output), '--', sys.executable, '-c', 'print(123)'], capture_output=True, text=True)
            self.assertEqual(p.returncode, 0, p.stderr)
            rec = json.loads(output.read_text())
            self.assertEqual(rec['exit_code'], 0)
            self.assertGreaterEqual(rec['duration_ms'], 0)

    def test_build_probe_propagates_failure(self):
        with TemporaryDirectory() as tmp:
            output = Path(tmp) / 'failure.json'
            p = subprocess.run([sys.executable, str(PROBE), '--label', 'fail', '--out', str(output), '--', sys.executable, '-c', 'import sys; sys.exit(7)'], capture_output=True, text=True)
            self.assertEqual(p.returncode, 7)
            self.assertEqual(json.loads(output.read_text())['exit_code'], 7)

if __name__ == '__main__':
    unittest.main()
