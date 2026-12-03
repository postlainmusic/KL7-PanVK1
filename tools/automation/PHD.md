# Automation directory map

- `dependency_guard.py`: offline conservative PAMA literal C/C++ include boundary and cycle check. Standard library only.
- `AUTOMATION_RULES.md`: local component limits and validation.

Run: `python tools/automation/dependency_guard.py --repo . --json`. Current coverage is explicitly narrower than a compiler/build-system dependency graph; add extraction from real build data when native targets exist.
