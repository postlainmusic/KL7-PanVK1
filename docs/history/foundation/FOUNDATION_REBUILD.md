# POSTLAIN FOUNDATION REBUILD

Status: **ACTIVE R&D REBUILD**. JDK contracts and independent quality source gate passed [CI #46646818482](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46646818482). Module integrity, P99 and Room export compiled in [CI #46647592339](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46647592339). Neither is device acceptance or a completed multiplatform migration.

## Executive architecture decision

The Android KL7 product remains the sole active build. The existing Java 17 platform core is a compatibility boundary, not disposable legacy code. New portable semantics must be specified and tested before any Kotlin Multiplatform migration. A trial KMP module must first demonstrate JDK, iOS and web target compilation with measured interoperability cost. Do not mass-port Android code on speculation.

- **Keep:** Android functional modules, Java 17 compatibility layer, Python tooling, upstream Mesa with existing licensing and build flow.
- **Refactor:** typed platform operations, error categories, version negotiation, dependency boundaries, adaptive UI scene/layout state, structured diagnostics.
- **Build independently:** POSTLAIN-owned native runtime with C/C++ ABI and actual executable/rendering qualification; do not substitute Android external intent handoff as engine implementation.
- **Modernize behind gates:** TypeScript cloud services only after wire-protocol parity and R2/OTA signature tests.
- **Do not change:** the default branch, production signing keys, Games contents, Mesa upstream, or device trust based on documentation alone.

## Foundation API v1 (additive)

- `FoundationContract`: major/minor compatibility and required feature negotiation. Provider has to advertise every required feature. No enum values, filenames or declared OS types imply executable capability.
- `FoundationOperations`: bounded error categories, typed result and graphics identity with a separate verified bit. Inspection never implies a rendered frame.
- API v1 is unchanged; additions are binary-safe to existing Android Java callers. Future ports require separately reviewed adapters.
- `ci/verify_foundation.py` compiles all portable Java sources under JDK 17, runs negative tests, rejects Android API leakage and checks immutable repository invariants.

## Acquisition quality gates

| Gate | Evidence required | Current state |
| --- | --- | --- |
| G01 Portable API and version negotiation | JDK 17 compilation and negative contract tests | CI PASS #46646818482 and #46647592339 |
| G02 Android APK regression | Actual workflow artifact and Android packaging tests | APK CI PASS #46647592339; physical APK acceptance pending |
| G03 Module dependency isolation | Graph check + integration and failure injection | Existing static checks only; full integration pending |
| G04 Android game runtime | POSTLAIN-owned binary executes game code and renders frames | NOT VERIFIED |
| G05 Native GPU qualification | Actual PanVK selected and rendered on KL7, fallback measured | NOT VERIFIED |
| G06 Secure module OTA | Malformed, expired, interrupted and rollback test matrix on device | NOT VERIFIED |
| G07 User data safety | Games byte-preserving migration on disposable device fixture | NOT VERIFIED |
| G08 Security and signing | New private production identity and audited key migration | BLOCKED, exposed development key |
| G09 UX and accessibility | Real display screenshots and controller-only acceptance | NOT VERIFIED |
| G10 Diagnostics and privacy | Authenticated tests, redaction and real device report | NOT VERIFIED |
| G11 Multiplatform feasibility | Working target adapter compiles on each OS | NOT IMPLEMENTED |
| G12 Production release | All gates passed and artifact provenance audited | BLOCKED |

## Engineering delivery rules

No new branch or workflow. Commit coherent changes to `postlain-console-v4`. Run existing Android workflow gates, preserving module-only change detection. Never skip critical failures with a green placeholder. No unauthorized background APK install. Protect `/storage/emulated/0/POSTLAIN_LAUNCHER/Games/`. A successful JVM gate is not proof of Android APK, GPU render, GTA V compatibility or real-device acceptance.

## Follow-on implementation order

1. Prove this additive foundation contract on JDK and Android CI without losing current behavior.
2. Introduce proper typed platform adapters for storage, graphics, media, input and updates, with failure injection.
3. Establish stable C ABI for an independently built POSTLAIN runtime, with tests for host handoff, ownership and error propagation.
4. Add adaptive, non-pixel-bound experience layout primitives and controller focus invariants.
5. Prove module atomic activation, interrupted update recovery and file migration on disposable data.
6. Run a KMP pilot; decide scope of migration using reproducible platform builds, not preference.
7. Perform production signing rotation, licensing/privacy review and physical KL7 qualification before any stable release.

No item above is completed merely by adding this document.
