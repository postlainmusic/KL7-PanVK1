# Fail-closed release qualification

- `release_gate.py`: deterministic final gate requiring real external evidence files, hashes, commit SHA, run IDs, signed artifacts, native login/phone/entitlement provider proof and Android device qualification. Always refuses release when missing. SOURCE ONLY; not run during owner source-first phase. An evidence JSON is supplied after actual qualification, no synthetic example marked PASS.

- Release signature now invokes actual Android SDK `apksigner verify --verbose` against the digest-checked APK. No valid apksigner or real signed artifact means gate fails.

## 2026-12-05 | Framework Qualification Engine
- `criteria.json`: canonical exact 186-item source registry with 33 domains and per-criterion ABI/header/source dependencies, required gate sets, explicit zero-default test allowlists, and 15 diagnostic probe mappings.
- `qualification_engine.py`: read-only standard-library Python auditor; checks tracker drift, source existence, test allowlists, CTest JUnit, on-device KL7 JSON provenance, duplicate proof, artifact SHA-256, source/dependency fingerprints, stale runs and cross-commit reuse via the existing CI change-impact planner. It never auto-accepts source-only or smoke-test results.
- `README.md`: commands, evidence schema, trust limitations and release gating.
- Existing `release_gate.py` remains the independent production/legal/provider gate, unchanged.

- Criterion-level host execution: `framework/tests/criterion_behavior_test.cpp` registers six separate CTests tied to IDs 03.1, 03.6, 05.6, 08.2, 13.1, 32.5. `criteria.json` allowlists those exact CTests; the Qualification Engine recognizes scoped behavior results independently of ABI contracts. The rest remain NOT_MEASURED, with Android/provider/owner approval unchanged.
