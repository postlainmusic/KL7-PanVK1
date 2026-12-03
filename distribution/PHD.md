# Distribution component map
- `release_manifest.py`: reproducible SHA-256 and size verification for the real Android developer APK; creates manifest from artifact bytes, not expected builds.
- `retention_plan.py`: pure dry-run Commercial-mode planner (max 12/platform, protect two Stable); never deletes R2 objects.
- `tests/test_distribution.py`: offline package manifest integrity and future retention policy tests.
- `DISTRIBUTION_RULES.md`: trust, publication, zero-cost and deletion guardrails.
- Actual Development distribution upload lives in the existing `.github/workflows/android-build.yml`; verifier and R2 object paths are controlled by the public website's Pages Functions.
