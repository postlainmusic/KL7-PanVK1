# POSTLAIN CORE PRO+ — Master Roadmap 1.0

> **One Core. Multiple Experiences. Every Device.**
> Status: ACTIVE PLAN (not a claim of implementation). Started 2026-11-30.
> Repository: `postlainmusic/KL7-PanVK1`; sole development branch: `postlain-console-v4`.
> Reference rules: [POSTLAIN_RULES.md](../POSTLAIN_RULES.md); open feedback: [#7](https://github.com/postlainmusic/KL7-PanVK1/issues/7); CONTINUUM: [#5](https://github.com/postlainmusic/KL7-PanVK1/issues/5); production signing blocker: [#6](https://github.com/postlainmusic/KL7-PanVK1/issues/6).

## Mission / Sứ mệnh

A modular, local-first, controller-friendly, multimedia and connected entertainment runtime: gaming, cinema, music, content, communication and social features. Android / non-root TECNO KL7 is the first real target. Windows, Linux, macOS, iOS and TV are portability *contracts* and later implementations, not claims of feature parity. iOS cannot act as Android's HOME launcher.

Architecture: **experience shell → domain engines → platform-neutral contracts / core supervisor → OS adapters → system APIs**, with opt-in Cloudflare services. Core never relies on Internet to boot.

**Critical rule:** a full 20-phase plan does not mean a 20-phase implementation already exists. Each 5% figure below is a roadmap allocation, **not observed progress**. A milestone requires evidence, not just a merged commit or green CI.

## Stage A · FOUNDATION (phases 01–04; planned 0–20%)

### Phase 01: Technical research and current-state audit (5%)
- Inventory existing Android modules, JNI/native GPU, manifests, permissions, API levels, CI workflows, Cloudflare Workers and current dependencies.
- Map what is implemented, merely declared, restricted by Android, and physically unverified.
- Identify secure signing exposure, lifecycle/restart issues, the long-lived `ConsoleHost` coupling and missing contract tests.
- Research and cite OS APIs and relevant reference architectures, including Android AOSP, Windows, Linux, Apple, SteamOS/Valve, Xbox GDK, PS5 public SDK descriptions, Netflix, Discord, Kodi and Matrix. Respect upstream licensing and Mesa's AI-policy boundaries.
- **Gate:** reproducible inventory and risk register with links to source, no invented device telemetry.

### Phase 02: Architecture, interfaces and build standards (10%)
- Document module ownership, boundaries, platform capabilities and permission contracts; version public-facing internal APIs.
- Keep existing 14 Gradle modules and unchanged native PanVK artifact cache; do not fork the APK pipeline or create unnecessary branches.
- Build targeted regression checks and a dependency boundary report. Fast failures are independent of full PanVK compilation.
- **Gate:** architecture specifications + executable boundary checks + valid existing Android build.

### Phase 03: Minimal Core runtime (15%)
- Introduce a small, Java-17-compatible platform-neutral supervisor, event mechanism, service lifecycle and immutable capability snapshots; avoid premature Rust rewrite.
- Build an Android adapter that *observes* real, user-granted capabilities rather than assuming permissions or system privileges.
- Attach runtime to Activity lifecycle behind a minimal, reversible integration point.
- **Gate:** deterministic standalone tests, Android compilation, no launcher UI regression, no new background daemon.

### Phase 04: VAULT / reliability foundations (20%)
- Establish signing/key threat model, release-blocking security checklist, crash recovery/safe-mode contract, diagnostics redaction and structured verification records.
- Design least-privilege policies and process/Activity death recovery before allowing plugins or remote configuration expansion.
- Existing public CI development signing credentials remain a **production blocker**; migration needs separate tested signing lineage or package strategy. Never silently rotate the key or break installed OTA users.
- **Gate:** security audit + tests + CI + compatible Android APK + device smoke test; sign-off distinguishes source/CI/device. Phase 04 is **not complete** until that evidence exists.

## Stage B · DEEP SYSTEM INTEGRATION (phases 05–08; planned 20–40%)

05 **NEXUS / Android System**: HOME role, package/launcher visibility, usage & runtime permissions, storage SAF, input, media and hardware capability discovery; non-root boundaries.

06 **Resource & multitasking**: foreground/background policies, task & resource budgets, memory, power and thermal, avoiding unrestricted control of other apps.

07 **RESUME**: session persistence, death/restart reconciliation, media & focus restoration. No false claim of Xbox-style third-party process snapshots.

08 **CONTINUUM PRO+**: signed data-only firmware A/B, resilient APK installer, range resume, update deferral, canary, verified assets, rollback policy, OTA physical restart/re-entry acceptance. Native executable updates still require Android's installer.

## Stage C · MULTIMEDIA & GAMING (phases 09–12; planned 40–60%)

09 **PULSE**: GPU/graphics adapters, frame pacing, Vulkan runtime tests and real 3D benchmark on Mali-G57 MC2; measure FPS and CPU/GPU/thermal where genuinely available.

10 **CINEMA**: YouTube official IFrame + Local (current scope), Media3/LibVLC player, thumbnails, metadata, index, subtitles, resume, PiP, accessibility and errors. DRM/streaming only where licensed and supported.

11 **SONIC**: native audio abstractions, focus, routing, playback sessions, background playback subject to OS requirements, EQ/DSP with battery budget.

12 **ATLAS**: app/game discovery, content library, metadata/artwork, search, caching, input, per-game profile, source provenance and correct Play Store handoff.

## Stage D · CONNECTED ECOSYSTEM (phases 13–16; planned 60–80%)

13 **Cloud/Identity**: account and device identity, local-first cache, sync, Cloudflare gateway, minimal-cost services.

14 **RELAY**: opt-in realtime events, presence, messaging and voice/video foundation, reconnect and offline queue; reviewed crypto protocols, not custom encryption.

15 **CONNECT**: profiles, friends/follows, communities, moderation, privacy and potential POST"LAND" integration.

16 **LINK**: device pairing, handoff, casting, remote control and portable session contracts; platform restrictions and consent apply.

## Stage E · EXPERIENCE & PRODUCTION (phases 17–20; planned 80–100%)

17 **FLOW**: cinematic GPU UI, original POSTLAIN metallic P identity, animation/reduced motion, focus, input, accessibility and responsive layouts.

18 **Experience integration**: Home gallery, Library catalog, Cinema entry, System real controls, console/phone modes and backlog #7 physical visual acceptance. Navigation should remain deliberately simple.

19 **Portability**: shared contracts tested against Windows, Linux, macOS, iOS and TV prototype adapters where build/test environments exist; not guaranteed commercial ports.

20 **Production hardening**: threat modeling, production signing migration, crash/ANR, OTA fault injection, memory and frame-time regression, battery/network/thermal trials, documentation, release gating, actual device validation.

## Milestone anchors (every two phases)

| Target | Codename | Scope |
| --- | --- | --- |
| 10% | GENESIS | Research and architecture |
| 20% | FOUNDATION | Core runtime and VAULT baseline |
| 30% | NEXUS | Android and resource management |
| 40% | CONTINUUM | Session and update reliability |
| 50% | SPECTRUM | Graphics and cinema |
| 60% | HARMONY | Audio and content |
| 70% | SIGNAL | Identity and messaging |
| 80% | ECOSYSTEM | Community and device link |
| 90% | EXPERIENCE | UI framework and integration |
| 100% | CORE PRO+ 1.0 | Hardened core baseline |

## Architecture invariants

1. **One branch, one APK pipeline:** preserve `.github/workflows/postlain-build.yml` and `.github/workflows/release.yml`. Delete any one-shot workflow YAML after verification; preserve CI logs and artifacts.
2. **Core-first, no rewrite theater:** keep functioning Java/C++ and Gradle modules. Consider Rust only after a measured migration decision.
3. **Platform truth:** distinguish hardware support, manifest declaration, permission grant, runtime readiness and physical behavior. Root/system signatures are not assumed.
4. **Safety:** cryptographically verify update artifacts; remote firmware is declarative **data only**, never downloaded DEX/SO/scripts. Protect user files and secrets, respect OS installer UX.
5. **Resources:** opt-in network/background services, lazy initialization, bounded queues, per-feature resource budget, stop gracefully.
6. **Reliability:** explicit lifecycle, error containment, offline boot, versioned contracts, crash-safe persistence and reversible migration.
7. **Experience:** existing approved artwork and P emblem preserved; no fake controls, fake GPU metrics, or generic template replacement.
8. **Evidence:** `SOURCE`, `CI`, `DEVICE`, `SECURITY` tracked separately. Green GitHub Actions does not equal tested TECNO KL7.
9. **Cost & licenses:** reuse OSS with compatible licenses; no unapproved paid cloud dependencies; respect upstream Mesa restrictions.
10. **Progress:** issue tracker + bilingual (EN/VI) 10%-milestone notes; never declare a phase complete solely because documentation was committed.

## Build and verification approach

1. Start with no-cost, fast source / pure-Java Core contract tests and automated risk checks.
2. Run existing Gradle Android tests/assemble with cached unchanged modules and existing cached PanVK artifacts, still package/sign APK for native changes.
3. Inspect GitHub workflow status, log errors and release manifest; preserve existing signing identity until migration is tested.
4. Device smoke: launch, navigate, switch HOME, playback, background/foreground, update, failure recovery, performance and UI capture on actual TECNO KL7.
5. Record accepted/not accepted evidence and next phase in GitHub. Report actual metrics only, with reproducible test conditions.

This document supersedes roadmap summaries in conversation, **not** the active unresolved feedback or existing on-device realities.
