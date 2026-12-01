# POSTLAIN FORGE 2.0 - Android build engineering

Status as of 2026-12-01: **implementation candidate, not accepted**. This file describes real source contracts, not physical device evidence. The companion baseline report uses observed GitHub Actions timestamps.

## Ownership

- Single branch: postlain-console-v4.
- Existing workflows only: Android APK/module pipeline and standalone GPU pipeline.
- FORGE planner: ci/modular/detect_changes.py.
- Android module DAG: tools/repo_intelligence.py reads real Gradle project dependencies and reverse-transitive impact.
- Content fingerprints: SHA-256 over tracked Git object identities, paths and schema domain. Never treat a mutable filename as a trusted artifact digest.
- Independent module release baselines: each signed CONTINUUM manifest entry has its own sourceCommit; APK has its own release commit.
- Unknown/non-ancestor baselines cause conservative building while disabling that channel's publication. No guessed PASS.
- Module releases include sourceFingerprint plus existing content SHA-256, version, ABI, SDK and hardware contract. This is **not** an Android code-signing key and cannot replace the manifest's ECDSA signature.
- CORE APK remains one Android application. Its Gradle project dependency graph controls incremental compilation; data-only updates remain separate signed packages.

## Cache and build design

- Gradle dependency/build output cache via gradle/actions/setup-gradle and versioned GitHub Actions output cache. Gradle validates task inputs; do not deploy build products directly from untrusted cache without normal artifact validation.
- Android APK checkout explicitly skips Mesa submodules. Independent GPU job retains Mesa sources, Meson caches and ccache.
- SPIR-V shader cache is keyed on committed shader sources and Vulkan target; no compiler installation if exact artifacts exist. Every restored shader gets bounded header/size validation. Freshly compiled assets also go through spirv-val.
- Gradle configuration cache is requested as part of the build and must pass real AGP/Gradle compatibility checks. Persistence across ephemeral runners requires repository-secret GRADLE_ENCRYPTION_KEY for the official setup-gradle action. **Do not** cache unencrypted configuration state; secrets might be serialized.
- A remote Gradle build-cache backend is **not configured**. Adding one requires authenticated access, immutable content-addressed writes, checksum/signature validation, TTL, quotas and proof of cache equivalence. Cloudflare R2's release store is not automatically a safe Gradle cache.
- Do not break existing signing, monotonic versionCode, OTA URLs or non-root package install consent.

## Build quality and evidence

- PR/push tests include real planner scenarios: docs/diagnostics/test-only, per-locale, GPU, APK/Core, absent remote baseline, explicit manual full rebuild, transitive graph and fingerprint invalidation.
- The Android pipeline retains mandatory integration, API, security and native checks. Shared source tests already run in the independent quality job; remove duplicate work only where exactly equivalent.
- ci/forge/measure.py records monotonic command durations and exit status with no command arguments or environment in telemetry.
- ci/forge/report.py generates structured run-local JSON. GitHub Actions preserves the report and Gradle task profile as artifacts, so Project Intelligence can inspect evidence without auto-committing reports and triggering CI loops.
- ci/forge/sbom.py emits SPDX 2.3 for Gradle's resolved debugRuntimeClasspath; this is **not** a full ELF/NDK transitive SBOM. GitHub artifact attestations bind provenance and the SBOM to the APK digest.
- No GitHub Actions success substitutes for a device install, update, controller test, game/video lifecycle or actual rollback test.

## Cloudflare / CONTINUUM

Keep existing OIDC authenticated publish and immutable per-run package URL, R2 conditional manifest pointer update, SHA-256 and signed client manifest. A module-only publish must not cause an APK repack. Do not alter the deployed Worker without verified contract tests and a safe rollback plan. Deployment and device acceptance are separate from source changes.

## Measured baseline and acceptance

Baseline is recorded in docs/engineering/reports/forge-baseline-2026-12-01.json from GitHub run 46649436220. No estimated targets should appear as benchmark results. Compare against the next completed run under equivalent inputs/cache state and capture timings per job and Gradle task. Extra validation remains required for remote cache, full native dependency SBOM, rollback health qualification, Cloudflare live publish, and real TECNO KL7 installation.

Current status progresses independently by area: planner IMPLEMENTED once committed; CI build, source tests, published artifact, Cloudflare update, and device acceptance stay unverified until their respective evidence is obtained.

## Full qualification and PROJECT INTELLIGENCE feed

Every Sunday at 02:13 UTC, the existing Android workflow runs a non-publishing full source/APK/module qualification on the single permitted branch. Its concurrency group is separate from the 15-minute diagnostics relay so that a periodic relay cannot cancel a long qualification. Manual workflow dispatch also forces all module jobs. Normal pushes stay selective and release only when the independent deployment baselines qualify.

All Python unit tests in tests/ now run together once in the source quality job. Individual APK/module jobs keep their separate package, ABI, language, cloud and native contract checks; exact duplicate unit-test commands have been removed.

ci/forge/aggregate_run.py reads GitHub Actions job and step timestamps under read-only Actions permissions, saves sanitized per-job duration and a measured-runner-seconds budget in a run artifact. This is not an invoice or device result. Independent app report artifacts include Gradle profiles and cache-state fields; they are not source-controlled to avoid CI loops.

The initial observed follow-up is docs/engineering/reports/forge-observed-2026-12-01.json, run 46652340020. Input and cache state differed from the baseline, so the apparent improvement is **not a controlled benchmark acceptance**. Run identical workloads with cold and warm caches and document runner parity before asserting performance gains.
