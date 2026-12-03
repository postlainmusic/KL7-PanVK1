# Engineering quality test map

- `test_tooling.py`: six offline unittest cases verifying permitted/forbidden include relationships, cycle detection, empty baseline, actual timing/exit codes.
- `ENGINEERING_QUALITY_RULES.md`: local test component safeguards.

Run: `python -m unittest discover -s tests/engineering_quality -v` from repository root.
