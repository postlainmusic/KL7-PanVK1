# Diagnostics directory map

- `build_probe.py`: local command wall time, result and optional JSON record. Not a real app build until a real app build command is supplied.
- `DIAGNOSTICS_RULES.md`: safety and privacy constraints.

Example: `python tools/diagnostics/build_probe.py --label local-smoke --out /tmp/postlain-probe.json -- python -m unittest discover -s tests/engineering_quality`.
