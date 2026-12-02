# POSTLAIN LAUNCHER | Unified Rules

**Status:** binding requirements for future implementation, not evidence of compiled code. Default and only development branch: `main`. The current repo is research/assets only; **no APK, driver source, Gradle/Meson, tests or GitHub Actions workflows are present**.

## Ownership and scope
- ChatGPT is the sole supported AI assistant. Read `AGENTS.md`, this file, and relevant design/engineering requirements before changes.
- Build one offline-first POSTLAIN ecosystem. Android non-root on TECNO KL7 is the first target; later platforms need separately authorized ports. Account optional for basic use. Commercial requirement: two-day trial then paid, subject to later implementation and platform policy.
- One `main` branch. Do not create branches, force-push, rewrite ancestry, restore old source automatically, or alter `backup_launcher`. Use one focused fast-forward commit per coherent change and validate new HEAD.
- Do not delete researched GPU measurements, device evidence, original P logo, screenshots/video, diagnostic metadata, unresolved feedback, or physical device data. **Never touch `/storage/emulated/0/POSTLAIN_LAUNCHER/Games/`** or unrelated phone storage.
- `docs/history/` is deliberately retired. Historical code and notes may still exist in Git history but are not part of the current baseline. Do not infer live features from archived commits or designs.

## Architectural boundaries for new implementation
- Future platform core owns stable state, contracts and portability. Android app shell owns Activity, permission/UI lifecycle and composition. UI/PRISM owns display/theme; LINGUA owns language; features own Home, Library, System, optional Cinema; CONTINUUM/updater, storage and diagnostics have explicit interfaces.
- Distinguish code compiled into an APK from independently signed data/resource packages and standalone native modules. Changes to Android source, manifest or embedded libraries may require an APK rebuild; downloading resources is not executable hot swapping.
- Define versioned contracts, typed errors, module compatibility, ABI/API, migrations and a one-way dependency DAG. No circular dependencies or feature-to-app imports. Changes to shared core require dependency-impact analysis.
- KL7 GPU experimentation is **separate from the launcher APK build and repo implementation**. Do not bundle Mesa/PanVK into the Android APK. Stock Vulkan fallback is mandatory; non-root/banking apps must remain unaffected.
- Never claim architecture, driver, feature extraction or build performance is realized until compiled, tested and qualified independently.

## Workflow, release and engineering discipline
- During this clean baseline, maintain **zero** build workflows. New pipelines/modules require explicit approval; Android and KL7 GPU tasks must not cause each other's builds. Selective rebuilds must include transitive dependencies and verified cache keys. Measure cold/warm build latency before claiming improvement.
- Before code changes inspect real consumers, diagnostics, dependencies, API compatibility and edge cases. Implement real functionality, not placeholders presented as finished features. Keep changes cohesive with lifecycle, concurrency, error handling and bounded resource use.
- Use maintained, legally reusable dependencies, pinned reproducible versions, license/provenance/security review. Third-party Mesa/Asahi contribution restrictions and authorship policies apply if sourced again.
- Build/test candidate with available compiler, lint, unit, integration, regression, negative, device/ABI, signing and security tests; failing tests must not be disabled for a green result. If tools are unavailable report NOT RUN.
- Apply versioned schema migrations on disposable fixtures, preserve saves and user files, enforce archive/input size limits and safe traversal checks. Never process 64 GB datasets entirely in RAM or upload without authorization.
- Publish only verified artifacts with hashes, compatible update manifests and reliable rollback. Previously exposed development signing identity is **not** valid for production. Production trust requires private keys and controlled signing. No silent Android APK installation/relaunch claims.
- Technical debt and unresolved defects should remain tracked in Issues with evidence, impact and exit conditions. Never close an issue without verification or overwrite concurrent work.

## Verification and reporting
- Required evidence ladder: **PLANNED → IMPLEMENTED → BUILT → TESTED → VERIFIED → ACCEPTED → RELEASED**. Each step requires separate proof; a green CI job, signed download, `dlopen`, or Vulkan microbenchmark does **not** prove device activation/gameplay.
- For every task report exact file changes, new commit SHA, automated checks performed/not performed, CI/artifact, physical TECNO KL7 evidence and known risks separately.
- On-device acceptance must demonstrate real navigation/controller focus, performance, crash/recovery, video/PiP, update behavior and unchanged `Games/` data as applicable. Diagnostic index alone never proves physical acceptance.

## Related consolidated rules
- [PRODUCT_AND_DESIGN.md](PRODUCT_AND_DESIGN.md): brand, console UX, controller, Cinema, Theme/Lingua and goals.
- [GPU_RUNTIME.md](GPU_RUNTIME.md): device-specific graphics, standalone driver eligibility, game runtime and data analyzer.
- [SECURITY_AND_ACCEPTANCE.md](SECURITY_AND_ACCEPTANCE.md): signing/privacy/storage, diagnostic security, tests and device acceptance.
