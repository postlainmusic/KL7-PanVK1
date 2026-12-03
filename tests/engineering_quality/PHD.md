# Engineering quality test map

- `test_tooling.py`: six existing offline unittest cases for dependency boundaries, cycles and real command timing/error propagation.
- `test_repository_intelligence.py`: seven offline unittest cases for scoped context, traversal rejection, PHD drift/sync preservation, dependency and ABI version protection.
- `ENGINEERING_QUALITY_RULES.md`: test component safeguards.

Run: `python -m unittest discover -s tests/engineering_quality -v` from repository root.

<!-- POSTLAIN-INVENTORY:START -->
<!-- Generated file/directory names only; descriptions above are human-authored. -->
- `ENGINEERING_QUALITY_RULES.md`
- `test_repository_intelligence.py`
- `test_tooling.py`
<!-- POSTLAIN-INVENTORY:END -->
