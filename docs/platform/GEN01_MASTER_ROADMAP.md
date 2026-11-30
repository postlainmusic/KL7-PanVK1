# POSTLAIN PLATFORM · GEN01 Master Roadmap

**Scope:** evolve existing repo into a long-lived multi-platform foundation. The 10% stages here are distinct from existing CORE PRO+ stages.

| Phase | Mission / Nhiệm vụ | Measurable gate / Nghiệm thu |
| --- | --- | --- |
| 01 · Architecture Intelligence | GitHub + Cloudflare audit, dependency/security/licensing map, Android baseline | Reproducible CI report; baseline build known; risk/issues and physical gaps tracked |
| 02 · Universal Architecture | OS contracts, capability registry, schemas, module manifest, ADRs | Pure domain tests with a mock platform; no unwanted Android import |
| 03 · Technology Validation | Benchmark portable Java/KMP/Rust + desktop UI options; tiny Windows x64 proof | Actual desktop runnable POC, measured tradeoffs, Android unaffected |
| 04 · Universal Foundation | Extract LINGUA, PRISM, configuration, local storage and security contracts | Same schema/tests on Android + Windows host, offline |
| 05 · Core PRO+ Evolution | Lifecycle, event, state, resource policies and diagnostics | Same actual domain implementation passes multi-host tests |
| 06 · Experience Engine | Responsive visuals, focus, gamepad, accessibility, motion, LINGUA | Android & desktop visual/input regression checks |
| 07 · Windows Developer Preview | Native Windows host, fullscreen, installed-game discovery, controller, media | Independently runnable Windows EXE with working Android regression |
| 08 · Universal Modules | Library, Cinema, Gaming, System, Continuum adapters | Platform capability matrix and end-to-end contract tests |
| 09 · Platform Infrastructure | Incremental CI/CD, artifact signing, publishing, manifests, OTA adaptation | Independent builds; verified provenance and platform-specific update flow |
| 10 · Production Readiness | Performance, security, crash/recovery, privacy, licensing and docs | Android + Windows accepted; future OSes scoped, not claimed shipped |

## Delivery-first execution / Ưu tiên ra tính năng

Deliver smallest useful slices **inside** phases. A minimal EXE prototype is desired during Phase 03, not withheld until Phase 07. Measure productivity, runtime memory, frame timing and packaging. Do not decide 'rewrite everything in Rust' before the comparison.

## Universal acceptance policy

`Audit → Design/ADR → Implementation → CI → Real host/device tests → Evidence → Release.`

A phase's number is **not** achieved by documentation alone. Known open gates remain explicitly marked. Every actual milestone release carries EN/VI notes.

Current delivery and outstanding acceptance for Phases 07–10 are tracked in [Developer preview and release readiness](GEN01_RELEASE_READINESS.md).
