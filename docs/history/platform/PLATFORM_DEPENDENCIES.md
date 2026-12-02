# GEN01 Phase 01 · Portability Classification / Phân loại mã nguồn

Based on source imports, build plugins and selected actual files. **Candidate** means reusable in principle; it does not imply Windows/iOS compilation has succeeded.

| Component | Classification | Treatment | Evidence |
| --- | --- | --- | --- |
| `LinguaRuntime` | UNIVERSAL CANDIDATE | REUSE, then contract-test and extract | Only Java core imports; independent `javac` CI tests |
| `PrismTheme`, `PrismRuntime` | UNIVERSAL CANDIDATE | REUSE and version schema | No Android import; immutable theme fields |
| `CoreProCapabilities`, event/session/policy classes | PORTABLE CANDIDATE | EXTRACT | Java-based domain, some tests without Android SDK |
| `AndroidCapabilityProbe` | ANDROID ADAPTER | WRAP | Roles, AppOps, Context, permission checks |
| `AndroidLinguaController`, `AndroidLinguaPackUpdater` | ANDROID ADAPTER | WRAP storage/http/scheduler | Android context, main Looper, SharedPreferences |
| `ConsoleHost` | HIGH COUPLING / ANDROID UI HOST | STRANGLER extraction | 68,463-byte Android Activity with JNI/UI/state |
| `HomeScreen`, `SystemScreen`, `CinemaWorkspace` | ANDROID PRESENTATION | KEEP then ADAPT | Android Views/UI interactions |
| `:modules:data` | ANDROID PERSISTENCE | WRAP repository API | AndroidX Room |
| Cinema playback | PLATFORM MEDIA | WRAP | Media3 and LibVLC |
| `src/panfrost` and Mesa | SPECIALIZED NATIVE / UPSTREAM | ISOLATE | Mali/KBase Android GPU, not Windows core |
| `cloudflare/lingua`, `services/*` | BACKEND SERVICE | VERSION API | Cloudflare Workers and secrets |

## Platform boundary policy / Chính sách ranh giới

- Shared domain code may depend on generic types and versioned contracts, **not** Android Activities, Apple UI, Win32, native window handles, specific cloud Workers or privileged GPU devices.
- Host/adapter owns lifecycle, permissions, memory/resource observation, fonts, media output, hardware rendering and package installers.
- Capability registry returns AVAILABLE, REQUIRES_CONSENT, RESTRICTED or UNKNOWN with evidence; API presence alone is not permission.
- Prefer keeping proven plain Java logic for Windows proof rather than prematurely rewriting every line to Rust.
- Genuine iOS/macOS support needs valid host and ABI bridge; sharing source semantics does not mean Java bytecode runs on iOS.

## Classification validation

Run `python3 tools/platform_audit.py --out platform-audit.json`. Static import scanning can miss fully-qualified names, reflection and indirect dependencies. Manual architecture review and actual host tests remain required.

## Android host ownership update (2026-12-02)

`ConsoleHost` is now owned by `:modules:android-host` rather than `:modules:core`. The framework-neutral Core remains the `platform/` foundation; the Android-facing `:modules:core` library holds contracts and Android bridge classes. UI presentation components moved to `:modules:ui`. Home, Library and System have temporary compile-time dependencies on `:modules:android-host` until a typed host contract replaces their concrete activity parameters. No portability or device acceptance was performed for this change.
