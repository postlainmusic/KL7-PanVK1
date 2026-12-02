# POSTLAIN BIG UPDATE — 17-Part Execution Contract

Status: **IN PROGRESS**. This document is an implementation contract, not a claim that GTA V is playable. Device target: TECNO KL7 (Android 14, Mali-G57 MC2, GPU 0x90930010), non-root. Sole branch: `postlain-console-v4`. Preserve existing Launcher/Cinema/OTA and exactly three workflows.

## 01. Reference research
Audit NGLauncher APK and legal dependencies; independently verify ARM64 GTA V approaches, Mesa PanVK/Kbase, DXVK, Android ADPF, texture format limitations and third-party licenses. Do not copy proprietary engine binaries.

## 02. Unified architecture
Launcher owns Registry/UX/updates. GTA V execution lives behind a versioned Runtime contract. GPU selects only evidence-qualified drivers. Diagnostics spans all layers.

## 03. Launcher
Implement indexed SAF game discovery, persistent Game Registry, Game Hub, session manager, input-first interface, runtime version/compatibility reporting. Never imply a game-data directory alone is executable.

## 04. Execution engine
Separate process, ABI and linker audits, native dependency mapping, lifecycle transitions, CPU/GPU/render/streaming telemetry, safe sandboxed resource ownership. Confirm actual game binary and entrypoint before claiming native support.

## 05. GTA V
Identify legal game-data build, match an executable runtime, validate asset signatures, bindings, Story Mode entry, controller/audio/save and real applied settings. No invented settings, patches or FPS.

## 06. GPU
Qualify stock Mali Vulkan and PanVK separately: LOAD, DEVICE, PRESENT, TEXTURES, SHADERS, SCENE, GAMEPLAY, ENDURANCE. Vulkan swapchain success is not gameplay proof.

## 07. Runtime directories and storage
Keep existing `Runtime/` compatibility and introduce `Runtimes/` for future architecture. Driver executables cannot be blindly loaded from public storage.

## 08. Diagnostics
Preserve owner-approved two-way GitHub↔Cloudflare↔device diagnostics; sanitized trace IDs and individual component logs, native crash evidence and rollback actions. No arbitrary device shell.

## 09. Repository
Maintain single branch and existing Android modules, work incrementally, preserve Mesa upstream policies; no unnecessary restructuring.

## 10. Build system
Reuse Gradle/Meson/ccache/build artifacts; protect signing, provenance and version monotonicity; no new workflow files.

## 11. Updates
APK for executable changes as required by Android; signed and versioned non-executable profiles/configuration may update separately. Fail closed on signature/compatibility mismatches.

## 12. Roadmap 0–100
Gates: (0–10) audit; (10–20) contracts; (20–30) engine handshake; (30–40) graphics bring-up; (40–50) first gameplay; (50–60) settings & UX; (60–70) optimization; (70–80) automated diagnostics; (80–90) regression; (90–100) signed release. Percentages denote acceptance gates, not observed progress.

## 13. KL7 performance lab
A/B stock-vs-PanVK, 360p/480p/540p/720p, frame time P95/P99, FPS 1% low, CPU/RAM/thermal, texture and shader stalls. 30 FPS baseline is a trial, not a performance promise.

## 14. Recovery
Fallback to qualified driver, cache invalidation, safe folder permission refresh, outbox retry and native crash evidence. Never delete original game data or saves automatically.

## 15. Risk register
Blockers: genuine GTA execution backend, Android linker/SELinux restrictions, Mali BC texture support, memory/thermal, licensing, game-data version compatibility, and physical-device evidence.

## 16. Definition of done
Gameplay in Story Mode, real save/load, controller/audio, settings confirmed applied, 10 cold starts, 20 resume cycles, 60-minute sustained play, driver qualification and no critical Launcher regressions. CI PASS alone is insufficient.

## 17. Operating principles
Evidence-first, root-cause-first, compatibility-first, adaptive FPS for KL7, security-first, incremental commits, no fake progress, retain all features and report proof separately from assumptions.

## Incremental implementation now
- KL7/GTA launch profile contract and optional V1 runtime hints. External V1 engines may ignore new extras; report this accurately.
- PanVK qualification policy requires explicit signed, fresh, exact-build G0–G7 evidence; absent evidence, choose stock backend (not a claim stock plays GTA).
- Cloudflare read-only catalog for baseline device profile and driver requirements. It distributes metadata only, NOT executable drivers or arbitrary commands.
- Automatic JDK and Worker tests within existing Android CI; no additional GitHub Actions workflows.
- The existing Diagnostics V1 owner-consent channel remains intact and must not be overwritten.

## Unresolved hard gates
A real game executable/runtime integration, verified graphics translation (if required), on-device BC texture/WSI performance and full GTA V gameplay remain unverified. All gates remain OPEN until tested on physical KL7.

## Settings & Cloud Catalog integration (incremental)
The Game Hub now persists per-game GTA profiles and provides ADAPTIVE, PERFORMANCE, QUALITY and CUSTOM launch hints, including resolution, scale and FPS target. The Android application uses a read-only Cloudflare advisory catalog, never applies unsigned remote driver changes, and continues offline with a local profile. External Runtime V1 recipients may ignore optional extras; these hints must not be displayed as confirmed game settings until a runtime returns actual applied values.

## 2026-12-01 implementation checkpoint

- Verified GitHub build: https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46594326193 (success, source commit 8f2ae4939409f764d9363f71f7b88fb736c0fe4a).
- Cloudflare advisory catalog deployed under `postlain-runtime-catalog`, first Worker deployment 100% and workers.dev enabled.
- Existing Diagnostics V1 paired Android device present in Cloudflare KV, but the newly created diagnostic PING request (GitHub issue #20) has no device-result comment at checkpoint time; therefore real two-way BIG UPDATE verification is OPEN.
- Library implements persisted per-game settings hints; actual GTA V engine application/feedback remains OPEN.
- Latest CI passed Android contract validation, APK build/signature/provenance and Cloudflare Continuum publishing checks; this does not prove gameplay.
- Branch/workflow review: only `postlain-console-v4` branch and exactly three workflow files retained. No unrelated code or workflow changes.
- Release blocker: exposed development signing identity remains unsafe for production (existing issue #6); do not call this a signed production release.

## Implementation: bounded GTA data preflight and runtime session journal

A data check button now verifies selected known GTA V archive entries by reading only four bytes from each selected document provider URI. No game assets are copied, modified, or redistributed. A readable header is NOT proof of a supported game version. Checks run off the UI thread, report missing and inaccessible assets, and log sanitized outcomes.

External runtime handoffs now have a trace ID and a persisted fail-closed state machine. Handoff state is **DISPATCHED**, never automatically **RUNNING** without recipient acknowledgement. This prevents diagnostics from treating an external activity opening as proof of gameplay.

Critical remains: POSTLAIN does not yet contain a legally distributable GTA V execution backend; the native driver and renderer remain unqualified for real GTA gameplay. Master Plan #19 stays open.

## GPU capability scanner and packaged-driver inventory

Game Hub can now scan the system Vulkan device's BC1/BC3/BC5/BC7, ETC2, ASTC sampled-format feature flags and report GPU driver/API versions through the app's real NDK Vulkan implementation. This is capability advertisement, not an execution pass and not a PanVK gameplay benchmark. It can also stream-hash the packaged PanVK driver from the APK or extracted private JNI library without executing it. Results log to Diagnostics, and driver qualification remains UNVERIFIED until actual G0–G7 tests pass on the KL7.

## Isolated internal Runtime Host IPC

A non-exported Android service now runs in the app's `:postlain_runtime` process with a versioned Messenger IPC contract. The Game Hub can run a bounded, explicit host-process preflight on selected game data. The service reports `DATA_READY_EXECUTABLE_MISSING` rather than inventing a playable state; it never loads or runs third-party executable binaries. The IPC client has a 12-second timeout, logs delivery failures and unbinds safely. Real GTA V execution and device acceptance remain OPEN until a verified, licensable ARM64 backend is integrated.

## In-app file-backed game detection

The non-exported runtime process supports files located inside the user-approved `/storage/emulated/0/POSTLAIN_LAUNCHER/Games` tree, only when Android All Files Access is active and canonical-path containment has been verified. SAF content URIs remain valid. **External** engine handoff still requires SAF content URI grants; no arbitrary `file://` data is exported to another package.

## Per-game settings identity

GTA V launch hints are now keyed separately by a SHA-256-derived identifier for each selected game folder and data type. A one-time migration retains the previous single-per-format settings without exposing raw SAF document locations in preferences or diagnostics. Different GTA installations can now keep independent resolution, scale, FPS and performance mode preferences.

## Runtime-process native Vulkan probe

The private runtime service now loads POSTLAIN's own NDK probe library and queries stock Vulkan instance creation, physical-device enumeration, GPU identity and texture capabilities **inside the separate runtime process**. Output is captured through existing sanitized Diagnostics logs, including an explicit `NOT VERIFIED` path when JNI is missing. A native driver crash is isolated from the Launcher process, but still needs actual KL7 testing. These checks do not execute GTA V or establish gameplay compatibility.

## Original user-owned Java NativeActivity (no rewrite)
POSTLAIN switches to an AppComponentFactory that loads the original `com.thegwchr.fuzzy.GTAVNativeActivity` class from the imported private APK via DexClassLoader, instead of a hand-coded NativeActivity stub. This preserves its input/UI/native callback implementation and passes the same read-only app-private original engine library paths to Android's framework NativeActivity loader. Native app data root setup occurs in the component factory prior to Activity onCreate, while original APK ResourcesLoader is installed in the runtime application process. The game still needs a KL7 physical test to validate its original dependencies, renderer, surface and save files. No claims of gameplay success without evidence.
