# POSTLAIN Framework Qualification Engine

This is the **independent qualification ledger**, not an additional Framework
runtime and not a replacement for `release_gate.py`. It is offline, read-only
for repository source, and uses Python's standard library. No network calls,
payments, credentials, root, daemon, product Launcher shell, or production Cloudflare
mutations.

## Canonical inputs

- `criteria.json` contains one row for **each of the 186 exact Master Progress
  IDs and titles**, retaining all 18 Foundation and 15 Ecosystem domains. Its
  `source_status: IMPLEMENTED` field is a source claim, not verification.
- Every criterion names the owning native ABI, actual implementation/header paths,
  a registered host contract test, a set of required evidence gates, and explicitly
  allowlisted test IDs for each gate. Specific backend/Android source dependencies
  are attached where relevant.
- `diagnostic_probes` are deliberately **partial**, advisory observations from
  the user's KL7 fixture. They do not turn a broad requirement into PASS.
- `qualification_engine.py` rejects tracker drift, duplicate IDs, absent source
  paths, changed ABI test mappings, invalid test lists and unregistered tests.

The required gate vocabulary is `source`, `abi`, `behavior`,
`integration`, `device`, `security`, and `external`, selected per item.

## Run

```sh
python3 framework/ecosystem/qualification/qualification_engine.py \
  --repo . --report out/framework_qualification.json

# Optional evidence, only when each file is a real observation:
python3 framework/ecosystem/qualification/qualification_engine.py \
  --repo . --ctest-junit out/ctest-junit.xml \
  --device-report path/to/actual-KL7-export.json \
  --evidence path/to/actual-qualification-evidence.json \
  --report out/framework_qualification.json
```

The existing `build_apk.yml` runs the engine after selective CTest and uploads
its JSON as a separate **qualification report artifact**. Merely running the
engine does **not** request an APK.

`--strict-acceptance` returns nonzero while any release/owner qualification
remains unresolved; it does not silently mark requirements as accepted.

## Machine evidence contract

Only allowlisted, **criterion-specific** test IDs may support a gate.
The evidence document has `schema:1` and an array `records`. An example
**shape only, NOT an actual PASS or approval**, is:

```json
{
  "schema": 1,
  "records": [
    {
      "criterion_id": "08.2",
      "gate": "behavior",
      "status": "PASS",
      "test_id": "a_future_real_history_and_back_test",
      "run_id": "actual-real-execution-id",
      "source_sha": "0000000000000000000000000000000000000000",
      "fingerprint": "0000000000000000000000000000000000000000000000000000000000000000",
      "artifact": {
        "path": "actual/relative/artifact.json",
        "sha256": "0000000000000000000000000000000000000000000000000000000000000000"
      }
    }
  ]
}
```

The sample above is intentionally unusable. A meaningful proof requires a real
file, matching SHA-256 bytes, a real ancestor commit, an unchanged dependency
fingerprint and a real test ID registered specifically for the criterion's gate.
Find current expected gate fingerprints in the engine's full JSON report.
Six narrowly scoped native host behavior cases are registered for `03.1`, `03.6`, `05.6`, `08.2`, `13.1`, and `32.5`. They run as individual CTests and are reported as `HOST_BEHAVIOR_PASS` or `HOST_BEHAVIOR_FAIL` only when executed. They **do not** satisfy integration/device/provider gates or individually accept the whole criterion. Remaining behavioral, integration and device allowlists are empty until real tests are implemented and reviewed.
It does not treat an ABI smoke test as a feature acceptance test.

For cache reuse, the engine checks that the old source commit is an ancestor,
compares all declared source/test files, and consults the existing conservative
`ci_plan.py` dependency closure. If the planner is missing or relevant
dependencies changed, previous evidence becomes `STALE`.

## Outcomes and trust boundaries

- `SOURCE_PRESENT`: file exists; **not** proof of implementation quality.
- `HOST_CONTRACT_PASS`: reported by a CI JUnit XML test; **not** release ABI proof.
- `HOST_BEHAVIOR_PASS`: a criterion-specific native CTest passed; proves only the scoped operation, **not** the complete requirement.
- `PASS_RECORDED`: checksum, source and test ID are consistent **locally**.
  The offline engine cannot authenticate GitHub, device, or provider authorship.
- `OBSERVED_UNATTESTED`, `PARTIAL_PASS`: KL7 user-exported diagnostic evidence;
  **not** cryptographic Android/device qualification.
- `FAIL`, `BLOCKED`, `STALE`, `NOT_MEASURED`: honest unresolved states.
- `REVIEW_REQUIRED`: all machine records appear present, but independent
  reviewer/release attestation remains missing. No automatic `ACCEPTED`.
- `release_accepted` stays `false`. Actual release requires independently
  verified signatures, provider/legal owner approval, Android physical
  qualification and `release_gate.py` proof.

The current source does **not** provide independently attested proof for all
186 tasks. Green CI, one microbenchmark, a staged ABI version and a successful
APK build never imply a completed Framework. 
