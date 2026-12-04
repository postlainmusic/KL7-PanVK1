# POSTLAIN Platform Runtime | architecture and v1 qualification contract

## Current contract (Android-first, OS-neutral host)
A separately compiled C++20 static library, `postlain_platform_runtime`, wraps (does not replace) Controller ABI 1.6. Foundation is unchanged. The public C99 `plp_api_v1` table supports version negotiation and size checks; extensions after the first qualified v1 release must append, never reorder. Library linking stays static, with no permanent runtime process, dedicated worker, polling or telemetry upload.

Dependency direction: Product/Module -> Platform C ABI -> Controller C ABI -> Foundation C ABI. Android-specific probes and callbacks live outside the portable host. Module SDK is a borrowing convenience API, not an additional runtime.

## Ownership and state guarantees
- `create` owns a Controller; borrowed adapter userdata and module callbacks must outlive its use.
- Every public host operation is fail-fast, nonblocking at its admission gate. Destroy requires external handle-lifetime coordination; checked destroy retains the pointer if Controller cleanup is unsafe.
- Capability observations are externally supplied and generation-tagged. Only known AND hardware AND OS AND permitted AND runtime bits are available. Unknown never means supported.
- Same-generation divergent snapshots are rejected in Android adapter and Controller. Revocation can stop active modules; failed cleanup remains retryable by Controller.
- Native event gateway synchronously accepts capability and resource-pressure events without a hidden queue or scheduler. Payloads are borrowed only during the call.
- Explicit resource evaluations are pure advisory; actual budget application is an opt-in call affecting only the Controller-owned Foundation context.
- Recovery remains externally initiated, with the Controller owning backoff/circuit-breaker decisions and no implicit timer.

## Platform observation
Android NDK adapter reads Android API level, logical CPU count and RAM via supported native APIs when compiled on Android. GPU/graphics driver, permissions and dynamic thermal/energy state are intentionally *not* fabricated; a future Android app/SDK host must publish genuine OS/permission/lifecycle events through the documented adapter interface. On non-Android CI, Android device properties are unknown. Support for Windows, macOS, iOS, Linux and Web requires actual adapters before claiming runtime behavior.

## Security / privacy
No root, hidden permissions, privileged scheduling, process sandbox claims, game access, vendor driver manipulation, network telemetry, personal information extraction or upload. Access checks are only as trustworthy as the host-supplied permission observation. No self-healing claims for uncooperative or crashed in-process native code.

## Long-lived compatibility policy
1. Public C ABI major changes require a controlled migration. Compatible additions append table slots and bump minor.
2. Every public versioned structure uses `struct_size`; unknown features fail closed. Existing major/minor and object lifetime semantics remain stable.
3. Adapter contracts negotiate version independently and must never lie about capabilities. Changes to platform SDKs are absorbed in the adapter layer.
4. No hardcoded Helio G99 or device vendor path in the portable host.
5. Test compatibility with real C/C++ consumers, MSVC/Clang/GCC and Android/iOS cross-toolchains; source compatibility is not proof of binary compatibility on all ABIs.

## Scope of the 20-phase master plan
This source delivers an **Android-first core library foundation**: Host, ABI, capability security gating, typed event routing, Controller lifecycle and resource bridge, on-demand counters, compatibility/version negotiation, mock/NDK adapter, SDK and native tests. The full roadmap is NOT automatically 100%: remaining major deliverables include production Android Kotlin/JNI integration, real thermal/GPU permission adapters, OS process/window/filesystem service adapters, system-level recovery isolation, GPU performance validation, 72-hour soak, 10–15-year migration proof, full Windows/macOS/iOS/Linux/Web adapters and representative workload telemetry.

Engineering acceptance for this source requires clean native CMake/CTest, sanitizers, cross-compilation, ABI tests and offline dependency checks. Physical-device testing is tracked separately as DEVICE NOT TESTED. No performance target may be claimed without actual measurements.

## CI policy
Temporary cache-first workflows may qualify source; remove their definitions after qualification and retain links and evidence in PLOG. A permanent workflow or APK is not part of this scope.

## Verified source milestone (2026-12-04)
[CI run #47288547084](https://github.com/postlainmusic/postlain_launcher/actions/runs/47288547084) qualified implementation commit `88d09c1`: 9/9 jobs PASS including Linux GCC/Clang 22 CTests twice, Windows MSVC/macOS AppleClang native testing, ASan/UBSan, TSan, Android ARM64 NDK/iOS ARM64 static cross-build and offline governance. The existing Foundation uses C++20 atomic wait/notify and requires an iOS 14.0 or newer deployment target for this cross-build. No native-device runtime test was performed. Portable library v1 qualification is not the same as full Platform Runtime roadmap completion.

## Android Intelligence v1, device-driven loop (2026-12-04)
- Hardware / device / OS: Android native API level, CPU count, RAM and public Build metadata; no device profile hardcoding.
- Graphics / driver: explicit public Vulkan physical device discovery returns advertised API version, GPU name/vendor/device and raw driver version. GPU load, GPU clock and GPU power remain UNKNOWN.
- Resource: on-demand process CPU time, monotonic clock, peak RSS and system RAM. Memory occupancy and app CPU utilization are policy proxies, not measured global contention.
- Thermal / power: Android thermal status ordinal (not Celsius), battery remaining-charge tier (not watts or drain rate), with safety veto at severe thermal status.
- Permission: notification enabled, overlay and usage access independently observed via public Android APIs; unknown and denied remain distinct.
- Performance: synthetic 50k Controller reconcile sample, p50/p95/p99 of 4096 calls including timing overhead. No performance improvement claimed without comparative measurements.
- Adaptive feedback: caller-supplied thermal/memory/battery and two process CPU samples create conservative real-sample signal. Incomplete required samples return NOT_FOUND, never assumed safe.
- Diagnostic application: separate debug package ID, on-demand execution, no root, network, retained background worker or global performance knobs. The previous KL7 v1 run does not certify this new v2 functionality. Physical v2 test pending.

## Android Intelligence source qualification (2026-12-04)
[GitHub Actions #47291364567](https://github.com/postlainmusic/postlain_launcher/actions/runs/47291364567) on source `20948cc`: **10/10 jobs PASS**: native GCC/Clang 23/23 CTests twice, Windows MSVC, macOS AppleClang, ASan/UBSan, TSan, Android/iOS ARM64 static builds, offline governance and independently assembled Android ARM64 debug APK with uploaded artifact `POSTLAIN-KL7-Intelligence-v2-APK` (ID `15818899521`). Android v2 device execution is not verified. Only public on-demand observations and bounded policy proxies are implemented; this does not certify broad production hardware management, battery optimization, GPU utilization measurement or long-term device endurance.

## Android Intelligence 1.1: KL7 feedback correction
KL7 v2 observation (user supplied, physical test): 50,000 synthetic reconciles PASS and Vulkan Mali-G57 MC2 1.1.177; process CPU delta 51.1613ms across a 27.2433ms **benchmark** interval, while reported RAM occupied 87.2% with Android `lowMemory=false`. The older mapper clipped process CPU time per single core to 1000 and treated occupied RAM as pressure. This contaminated adaptive eligibility. v1.1 divides process CPU share by detected logical-core count; uses public ActivityManager.MemoryInfo.lowMemory and memory threshold rather than raw occupancy to derive conservative risk; requires their explicit presence and keeps unknown data fail-closed. The Android diagnostic now distinguishes synthetic benchmark from separate quiescent CPU window and prints controller policy/missing capability reason fields. The resulting values measure only local app CPU share and OS-reported memory-risk tiers; they cannot certify system-wide CPU demand, GPU load, watts, 24h longevity or true production workload performance. Cross-platform Platform ABI 1.0 and Foundation/Controller implementation unchanged. Android Intelligence 1.1 source qualification: [temporary CI #47294308698](https://github.com/postlainmusic/postlain_launcher/actions/runs/47294308698) on `bc7f388`: **10/10 jobs PASS** including Linux GCC/Clang 23/23 CTests twice, ASan/UBSan, TSan, Windows MSVC, macOS AppleClang, Android/iOS ARM64 cross-build, offline governance and Gradle APK artifact `POSTLAIN-KL7-Adaptive-v3-APK` (ID `15821906715`, ZIP 489490 bytes). Real KL7 v3 physical device validation NOT TESTED. Temporary workflow removed after qualification.

## Active Intelligence v1 source integration (pending CI)
One-shot explicit workload 2M-iteration CPU benchmark on Android is sampled with public process CPU clock, optional `/proc/self/statm` current RSS and `/proc/self/io` read/write counters when accessible. CPU is normalized per detected logical core count; I/O bytes are throughput observations, never saturation, and RSS is process-wide, never Runtime-only. The independent versioned `platform/active/` C ABI computes strict monotonic deltas with output preservation on errors and can project genuine measured workload CPU occupancy into an existing Controller resource signal without changing thermal/permissions/gpu/io. Android v4 APK reports measurements; a single on-demand active test does not prove system-wide resource control, GPU performance or idle power improvements. No autonomous continuous monitoring is introduced. [GitHub Actions #47295906355](https://github.com/postlainmusic/postlain_launcher/actions/runs/47295906355) qualified source `93271c297` with 10/10 PASS (GCC/Clang 24/24 CTests twice, ASan/UBSan, TSan, Windows MSVC, macOS, Android/iOS ARM64 cross-build, governance, Gradle APK). Artifact `POSTLAIN-KL7-Active-v4-APK` ID `15821063639`, ZIP 491982 bytes, digest sha256:b0616e45f9f140dc5a6163cb93247a99e50f8b168fb81a7badc0256145e01a23. Real KL7 v4 DEVICE NOT TESTED; no GPU-load, isolated runtime-RSS, energy efficiency or autonomous background control claimed. Temporary workflow removed.

## Active Intelligence v1.1: thermal-safe admission (qualification pending)
Observed real-device KL7 v4 Android thermal severity 3 (SEVERE), with Controller eligibility=1 and predicted resource pressure=500; the former diagnostic always ran optional 2M-operation CPU test. New versioned Platform Active Intelligence 1.1 offers caller-owned workload admission with fresh thermal and low-memory observations and optional public PowerManager power saver state. At thermal severity >=3, optional work is DEFERRED. Interactive work is REDUCED at 3-4 and DEFERRED at 5-6; essential/critical lifecycle work remains permitted, with advisory reduction. The diagnostic actually enforces optional deferral before CPU workload, no new idle threads, OS control, background monitoring or Foundation/Controller changes. This does not claim thermals improve or physical endurance until measured. Unknown/stale observations fail closed. [CI #47297468969](https://github.com/postlainmusic/postlain_launcher/actions/runs/47297468969) qualified source `65973f3`: **10/10 jobs PASS**, Linux GCC/Clang 24/24 CTests twice, ASan/UBSan, TSan, Windows MSVC, macOS, Android/iOS ARM64 cross-build and APK. Artifact `POSTLAIN-KL7-Thermal-v5-APK` ID `15821524594`, ZIP 493062 bytes, SHA-256 `406d600d1d12339a296a0c51d6c21e3dec31f5d7421a4294279275603cc928ce`. Physical KL7 v5 DEVICE NOT TESTED. Temporary workflow removed after qualification.
