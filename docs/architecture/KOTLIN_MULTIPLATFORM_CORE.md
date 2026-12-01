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
