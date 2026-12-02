# POSTLAIN FORGE Intelligence

Status: implemented source tooling; GitHub Actions and device acceptance are separate.

## Operation

The Android workflow runs the FORGE scanner on pushes and before manual APK builds.
It indexes all tracked repository files by Git blob identity, retains bounded
symbol/import/resource metadata for POSTLAIN-owned source and structural identities
for third-party code, and reuses unchanged SQLite records across GitHub Actions
runs. The existing tools/repo_intelligence.py supplies Android module dependencies
and reverse impact. First run creates a complete index; later runs invalidate only
changed or removed paths, then recompute cross-file checks using cached metadata.

The scanner detects missing Android manifest resources and invalid module dependency
graphs. It does not claim to be a full Kotlin compiler or an AST parser. After static
analysis, the same workflow compiles portable Kotlin tests and Android source without
packaging an APK. ci/forge/diagnostics.py correlates compiler signatures with the
static findings, deduplicates them, and writes a prioritized resolution queue.

Reports contain bounded source-relative paths and sanitized diagnostic codes. Raw
compiler output stays in the restricted Actions log/runner workspace and is not
uploaded as a report artifact. Cache content is disposable, contains no source bytes,
and may be rebuilt on misses. Auto-applying source patches is deliberately disabled:
a resolution recommendation is not a verified fix, especially for approved assets.

## Local commands

Run the scanner with a persistent local cache:

    python3 ci/forge/intelligence.py --cache .forge-cache/knowledge.sqlite3 --output /tmp/forge-index.json

After a compiler run, generate the triage report:

    python3 ci/forge/diagnostics.py --log /tmp/compile.log --index /tmp/forge-index.json --exit-code 1 --output /tmp/forge-resolutions.json

Regression tests:

    python3 -m unittest discover -s tests -p test_forge_intelligence.py -v

## Boundaries

The index is syntactic/structural evidence and cannot certify runtime behavior.
A compiler PASS is source verification, not APK publication or real TECNO KL7
qualification. Missing generated resources may require manual review. No production
signing, GitHub issue closure, or firmware/device interaction is performed.
