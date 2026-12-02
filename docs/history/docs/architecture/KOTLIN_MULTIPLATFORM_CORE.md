# POSTLAIN Kotlin Multiplatform CORE

## Real migration boundary
KMP 2.1.21 compiles `platform/kmp-core/src/commonMain/kotlin` into a JVM artifact **consumed by Android**. The platform-neutral `PortableCorePolicy` contains version/schema checks and signed-data activation decisions. The Android native `PostlainExperienceConfig` and `ConsoleHost` call these compiled APIs; this is not a documentation-only module.

## Compatibility and limits
- The existing `platform/core` Java17 41-file contract surface is retained to avoid breaking ABI and standalone `javac` regression suites.
- `platform/kmp-core` currently uses only `jvm()` to supply Android; it is a multiplatform module with `commonMain`, but **not yet** native iOS or other target outputs. Android SDK and PackageInstaller remain platform adapters.
- Core KMP changes always trigger APK rebuild. Cloudflare R2 continues to distribute signed DATA modules; it cannot hot-swap executable Kotlin/DEX without an app update.
- APK CI runs `:app:assembleDebug` and `:platform-kmp-core:jvmTest`; device tests remain independent.
- Kotlin compiler and stdlib may initially increase clean-build time and APK size; benchmark before claiming any improvement.
- Migration of CorePro services, state storage and cryptographic adapters is **not complete**. Convert contract groups with compatibility tests, do not remove Java types prematurely.

## Validation
`python3 ci/verify_kmp_core.py`, `python3 ci/quality_gate.py` and Gradle `:platform-kmp-core:jvmTest`.

## Expanded portable Core migration (2026-12-01)

Pure state machines have moved to `commonMain` with Android-consumed Java ABI bridges. Implemented Kotlin domain logic covers Experience activation/schema, Foundation/capability validation, Cloud handshake, consent-safe presence, resource/update budgets, realtime backoff, frame percentiles, media session, navigation/session restore, handoff windows, bounded event histories, revisioned snapshots, runtime lifecycle, state rollback guards, theme color remapping, and locale validation. The previous Java classes retain their public API for the Android client and JDK contract suites, but delegate relevant decisions to the portable Kotlin modules.

**Not yet migrated:** remaining Java CoreProRuntime orchestration, catalog parsing, host-specific files/cryptography, and platform implementations. The remaining Java code is explicitly not counted as complete KMP migration. KMP module still builds JVM for Android only. Physical KL7 qualification is separate from CI.

### Standalone graph and queue migration

The `PortableModuleGraph`, `PortableServiceSupervisor`, `PortableContentCache`, `PortableOutbox`, `PortableRetryState`, and `PortableRingBuffer` in Kotlin `commonMain` now supply the corresponding legacy Java facades. Java services and listeners remain compatibility adapters; the Kotlin module has no Android API, threading, network transport or downloaded executable entrypoint. Kotlin tests cover dependency cycles, reverse stop, service failure quarantine, LRU access order, retry deferrals, and bounded queues. Preserve the Java ABI for the existing Android launcher until all callers are migrated.


## Second-target verification and CorePro orchestration (2026-12-01)

The KMP core declares `linuxX64()` in addition to the JVM artifact consumed by Android. The quality job runs `:platform-kmp-core:linuxX64Test` against `commonTest`, independently of Android SDK or APK packaging. The Java `CoreProRuntime` ABI remains in place as a host coordinator; its portable lifecycle, refresh, view and playback policy decisions delegate to `PortableCoreOrchestration` in `commonMain`. `StateMigrations` remains a Java API adapter delegating schema migration steps to `PortableMigrations`.

This does not certify every legacy Java orchestration side effect as fully migrated, nor does it replace device qualification. Native Linux compilation must pass in CI before a successful multi-target claim.

### CorePro diagnostic domain presentation

CorePro diagnostic rendering and snapshot layout now run in Kotlin commonMain via `PortableCoreOrchestration.Diagnostic` and `diagnosticLines`. The Java host facade performs only snapshot collection and capability projection. Persistent storage, platform probes, and lifecycle effects remain host adapters. Both common test targets validate the portable diagnostic rules.

### JVM ABI and Native build separation
JvmStatic is an optional expected annotation declared only in the common JVM interop contract. The JVM target actualizes it with kotlin.jvm.JvmStatic, while Kotlin/Native erases it. Shared Cloud policy rejects invalid data with a portable exception, and the JVM CloudBoundary adapter maps that result back to SecurityException for existing Java callers. CI's Linux compile and shared tests remain the acceptance proof.
