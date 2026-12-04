# POSTLAIN Platform Runtime Ultimate | Acceptance ledger (2026-12-04)

This is the precise engineering acceptance record, not marketing. The platform
library and its caller-driven orchestration engine are built and CI qualified;
this does NOT certify the full 14-part Ultimate vision as complete. The owner supplied a real TECNO KL7 report for the earlier v8 diagnostic,
including successful Ultimate CPU, 2048-byte memory allocation, 64KiB cache
read/write/integrity and clean session shutdown. The extended Android event
and energy integration in the current source has NOT been device-qualified.

## CI evidence
- Source qualified: `c912e434739892df2b7dc6ac01bb9f5d261708f8`.
- Workflow run: https://github.com/postlainmusic/postlain_launcher/actions/runs/47307165974
- 10/10 jobs PASS: GCC/Clang, macOS, Windows, ASan/UBSan, TSan,
  Android and iOS ARM64 static cross-build, repository governance and APK.
- 27/27 native CTests PASS, twice on GCC runner; includes C99 Ultimate ABI
  consumer, session contract, 100,000 event/callback host soak.
- APK artifact ID 15826373364: POSTLAIN-Ultimate-Qualification-APK.
- This artifact is a temporary, foreground, one-shot Android diagnostic,
  NOT a shippable POSTLAIN Launcher.

## Shipped source and limits
| Goal | Actual evidence | Limit |
| --- | --- | --- |
| Foundation / Controller | Existing stable C ABI; no changes in Ultimate work | No new production throughput qualification |
| CPU Intelligence | One-shot process and calling-thread counters (Android); measured callback admission | Not whole-device CPU busy %, scheduling controls or thread ownership discovery |
| GPU Intelligence | Vulkan physical GPU discovery; actual KL7 v7 physical transfer 4 KiB, timestamp and fence PASS | Vulkan 1.0 compute shader source now implemented with validated embedded SPIR-V (256 uint32 outputs, real VkComputePipeline/VkCmdDispatch and checksum), but KL7 compute DEVICE NOT TESTED. Vulkan 1.0 64x64 offscreen raster renderer source now exists with validated original vertex/fragment SPIR-V and 4096-pixel RGBA8 checksum, but physical KL7 GPU execution is DEVICE NOT TESTED; presentation/swapchain and display FPS remain unimplemented. Old v8 transfer timestamp 5230 ns remains untrusted until corrected code runs on-device |
| Memory Intelligence | Allocator-backed `plu_alloc/plu_free` heap tracking with budget, pointer validation and leak-safe destroy, CI PASS | Counts explicit owned heap payload only, not overhead, whole Runtime/JVM or foreign allocations |
| I/O Intelligence | Public Android bounded 64 KiB app-private cache read/write/verify/unlink compiled into APK | KL7 v8 real 64KiB write/read integrity confirmed by owner's report; page-cache time is not flash bandwidth, fsync or saturation |
| Thermal | Caller-driven fresh observation gate, severity tiers, cooldown/hysteresis, critical/optional distinctions | No persistent OS thermal event subscription or automatic OS throttling |
| Energy | Battery/charging and PowerManager saver observations; conservative advisory conservation tier | New public Android SDK BatteryManager net current/voltage conversion is source-only until device-tested; cannot attribute power to SoC, GPU or Runtime |
| Adaptive work | Stateful RUN/REDUCE/DEFER session; epoch quotas, deadline, memory limit, provenance and callback result metrics | New managed scratch and actual per-callback wall/thread CPU profiling, but work still must be explicitly hosted; no external process/game control |
| Event engine | Synchronous lifecycle foreground/background/shutdown and observation events; no background threads | New explicit Android PowerManager/ComponentCallbacks2 Java event gateway and Activity JNI bridge added, device acceptance pending; no polling daemon |
| Fault isolation | Callback exceptions/status contained; failed units observed; checked memory and shutdown | Cannot preempt hung arbitrary native callback; no process sandbox or crash containment |
| Compatibility | Public Android SDK/NDK Vulkan and memory probing | Portable public-OS CPU/RAM host adapters now implemented for Windows/Linux/macOS/Android/iOS target builds and qualified on native runner OS; other OS capabilities, GPU drivers, complete adapters and Web remain incomplete |
| Platform SDK | C ABI callable from C99 and C++; separately versioned Ultimate ABI 1.1, Platform ABI 1.0 preserved | Non-owning C++20 UltimateView now added and tested; broader module SDK examples and platform-specific production qualification still outstanding |
| Security | No root, hidden permissions, telemetry upload, external storage access or device-driver hooks | Formal app sandbox and security threat-model audits not completed |
| Endurance | Deterministic 100,000-event host soak; allocation lifecycle checks; sanitizers PASS | Not multi-day on-device endurance or physical low-temperature/high-temperature recovery |

## Strict acceptance notes
- The Ultimate v8 APK contains native session CPU callback, true tracked heap
  allocation/free, and an optional app-private cache-file I/O callback.
- JNI signature now includes an explicit SDK `System.nanoTime()` capture time
  and private cache path; it no longer reads a missing timestamp argument.
- The app must call the foreground diagnostic manually. No background daemon,
  service, root or automatic optimization of other apps.
- Platform ABI 1.0 and Foundation/Controller implementation unchanged.
- Owner's physical KL7 v8 report confirms one-shot CPU callback, 2048-byte real allocation/free, 65536-byte cache write/read checksum, clean shutdown, and Vulkan transfer 4096-byte checksum. GPU timing 5230 ns from v8 is not spec-validated because timestamp query pool was not reset before first use. Fixed code requires new device verification.
- **POSTLAIN Platform Runtime Ultimate end-to-end production acceptance: NOT
  ACHIEVED.** CI acceptance of this source milestone: PASS. Do not label
  the full vision 100% until missing implementations and qualifying tests exist.

## New integrated engineering work awaiting qualification
- Repair Vulkan 1.0 timestamp query reset, HOST/TRANSFER memory barriers, and nonblocking query-result retrieval; never treat old GPU microseconds as production proof.
- Add independently versioned Ultimate ABI 1.2: bounded, owned scratch, auto-free on callback failure/exception; measured per-callback wall/thread CPU; effective post-epoch admission fraction; safe 1-byte allocation header sizing.
- Add real Android event bridge using public PowerManager thermal callback and ComponentCallbacks2 with explicit host-managed registration, lifecycle and shutdown; no automatic global service. JNI owns a session per Activity and forwards events.
- Add caller-supplied public Android BatteryManager current and voltage conversion with overflow/unsupported guards; this is net battery terminal electrical power, not per-module energy.
- Add true C and C++ regression tests for buffer ownership, callback faults, metrics and public battery provenance.
- New Android source, CI artifacts and physical KL7 event/energy results are not yet qualified at the time this section was drafted; update evidence after an actual CI run.

## Vulkan shader compute qualification in progress
- [Shader assembly + spirv-val run #47312626935](https://github.com/postlainmusic/postlain_launcher/actions/runs/47312626935): original GLSL Vulkan 1.0 compute shader compiled and SPIR-V validated, 240 words, without runtime shader compiler dependency.
- `plp_gpu_compute_android` provides capability-only query or real shader pipeline dispatch under explicit caller request. Its shader writes 256 checked words to a 1024-byte storage buffer; fence and timestamp are optional read-only metrics. Under no circumstances is a transfer command described as compute.
- KL7 diagnostic refreshes thermal/memory admission immediately before compute. Driver execution, checksum, and timestamp are **DEVICE NOT TESTED** until a fresh KL7 report.
- This does NOT complete display rendering, live GPU utilization, GPU clock controls, energy attribution, cross-platform graphics adapters or long-term device endurance.

## Offscreen raster shader verification awaiting device qualification
- [Original GLSL vertex + fragment compilation/spirv-val CI #47313572380](https://github.com/postlainmusic/postlain_launcher/actions/runs/47313572380): vertex shader 271 words and fragment shader 95 words, both Vulkan 1.0-compatible.
- `plp_gpu_render_android` creates a real graphics pipeline, 64x64 RGBA8 color image, render pass, framebuffer, one full-screen triangle draw, image-to-host staging copy and per-pixel integrity check. No external display is touched.
- Android diagnostic independently refreshes thermal/memory admission before optional render. Full driver execution, correct pixels and fence require KL7 physical verification. No swapchain FPS or mobile game rendering production claim.

## Public host adapter and SDK source integration
- Public OS host metadata adapters for Linux, Windows, macOS, Android and iOS target toolchains are added as explicit, caller-driven C API. Only CPU logical count and physical memory are reported; OS-specific permissions, GPU and runtime performance are never inferred.
- A public host adapter intentionally has no capabilities callback. Platform Host reports UNKNOWN until a real host-provided capability snapshot exists.
- Header-only C++20 UltimateView exposes observed admission, lifecycle, buffered work, measured execution and snapshots without owning or hiding destruction failures. A C++ host+Ultimate integration test is part of the regression matrix.
- Native CI qualification is required for each desktop OS; Android/iOS cross-compilation alone is NOT proof of mobile execution.


## Final integrated qualification record, 2026-12-04
- **Engineering source tested:** `2a0a0153c74b35317662be1b0354ba61d0fbe897` at [GitHub Actions run #47315363709](https://github.com/postlainmusic/postlain_launcher/actions/runs/47315363709), **10/10 jobs PASS**, across GCC, Clang, macOS, Windows, ASan/UBSan, TSan, Android ARM64 NDK static, iOS ARM64 static, governance and foreground diagnostic APK.
- GCC runner **34/34 native CTests PASS, executed twice**, including C ABI, C++ SDK integration, public OS host metadata, Vulkan compute/raster SPIR-V structure, original 100k-event soak, and new 200k-event real-owned-buffer fault-soak. Sanitizer jobs also reported PASS; this is finite host verification, not a multi-day hardware stress test.
- **Android build artifact:** `POSTLAIN-Ultimate-Integration-APK`, artifact ID `15830746632` (GitHub ZIP size 528014 bytes, SHA256 `7b7a1f5630215b0c1c234ac43ce0435c3cb35e437581091973fcbf00596a0d5b`). This is a foreground, owner-invoked diagnostic shell, not a permanent Launcher or production release.
- Fault hardening: every admitted and actually invoked callback now consumes its epoch quota whether it succeeds, returns error or throws. `platform_ultimate_fault_soak_test.cpp` checks 200,000 event/admission iterations, actual 1..256-byte owned allocations, intentional failures and thermal/memory/power deadlines with no live bytes at the end.
- Vulkan compute and offscreen raster implementation code built into Android ARM64 APK; embedded SPIR-V separately compiled/validated in [compute shader CI #47312626935](https://github.com/postlainmusic/postlain_launcher/actions/runs/47312626935) and [graphics shader CI #47313572380](https://github.com/postlainmusic/postlain_launcher/actions/runs/47313572380). GPU **driver execution on physical KL7 has NOT been tested for these new paths**. A graphics pipeline and shader compilation is not yet evidence of Mali runtime correctness, display rendering or game FPS.
- Java thermal/memory callback gateway, public battery terminal current/voltage conversion, real heap attribution and public OS host adapter compile/integration qualified in CI. Physical KL7 validation after older v8 remains missing; v8 device report from owner does not validate new v9 code.
- The **full owner-approved 14-item Ultimate production outcome remains NOT ACHIEVED**: hardware-device shader execution/endurance, production frame-presentation path and sustained FPS, true per-module energy attribution, broad capability-complete per-OS adapters, formal security sandbox audit, multi-day hardware endurance and other explicit acceptance gaps persist. No claimed 100% completion without evidence.

**CI success means source/toolchain gates pass. It is not a fabricated GPU, battery or game-performance result.**

## Integrated eight-domain coordinator qualification (pending)
The previous standalone CPU/GPU/IO diagnostic PASS does not by itself demonstrate a workload scheduler. The newly added `platform/ultimate/postlain_unified_coordinator.h/.cpp` creates a **single caller-controlled decision/execution loop** spanning CPU, GPU compute, raster and IO. It jointly considers: (1) priority/age fair scheduling and measured CPU callback time; (2) actual user-owned Vulkan work through callbacks with measured wall-time feedback; (3) level/power-save/network-free net battery power advisories and caller-estimated microjoules; (4) real owned scratch plus public memory-headroom safeguards; (5) refreshed thermal observations/cooldown; (6) per-ID fault breaker and retry after expiry; (7) public Android host event/SDK integration plus native OS metadata adapters; (8) explicit end-to-end aggregate measurements and multi-platform test gates.

**Boundaries:** No work is scheduled for unrelated apps; user-defined jobs must actually participate. Battery terminal watts are not module watts. Cannot safely kill a blocked native callback inside its host process; a true process boundary and production OS-specific integration are outstanding and must not be called complete. This release is NOT declared production-ultimate by API name alone. A new KL7 physical report is required to validate integrated dispatch. Cloudflare is deliberately absent from the on-device hot path and no live account resources are touched as part of runtime core work.

Physical evidence from owner-supplied KL7 v9 log, distinct from integrated Coordinator: real GPU shader 256 32-bit outputs/checksum PASS (GPU timestamp 8076 ns), offscreen raster 4096 verified RGBA8 pixels/fence 1504923 ns, Vulkan transfer checksum 4096 bytes PASS, 64KiB private cache read/write checksum PASS, owned buffer released, Android event gateway 4 accepted/0 rejected. These are one-shot real-device measurements with different scope than sustained game FPS, whole Runtime RSS, workload-specific energy, thermal endurance, and integrated Coordinator acceptance. The new integrated execution code was not in this previously supplied APK.

## Integrated process fault boundary
A synchronous, explicitly requested child-process runner is implemented for Windows, Linux and macOS host OS APIs. It reports normal, abnormal and timed-out child exits, terminates timed-out children and feeds failure status back to the single unified coordinator for bounded cooldown and explicit retry after a fresh host tick. Host process isolation and native C++ callback exception containment have different guarantees; untrusted binary execution is NOT sandboxed and unrestricted Android/iOS process spawning is not supported. Device-side GPU driver hangs still require a distinct Android app process/service design, which cannot be honestly claimed by this code. This work is subject to CI/native host qualification and cannot be reported complete solely because source was committed.

## OS resource collection source integration
The host resources adapter adds real **one-shot** Windows battery percent/available RAM, Linux MemAvailable, and Apple Mach/sysctl available-memory estimates. These preserve source provenance and known masks and do not claim CPU/GPU governor control, app battery joules, actual thermal status on desktop, or Android/iOS unrestricted services. Platform ABI 1.0 remains untouched. Native Linux/macOS/Windows CI will verify these APIs after the combined qualification run.

## 2026-12-05 integrated coordinator safety and Android repeated-work qualification
- Owner's actual pre-change TECNO KL7 output verified **4/4 real CPU, Vulkan compute, raster and private I/O callbacks**, no unified callback faults. Compute/raster whole-callback wall times ~113/117ms include Vulkan initialization; they do not equal dispatch/fence timing or actual game FPS.
- Coordinator now does not evict a currently cooling breaker identity to admit a new ID; if all 32 are cooling, it refuses new identity registration instead of bypassing logical fault isolation. OS memory headroom protects noncritical fixed scratch before allocation. Owner-estimated energy budgets fail closed for optional/interactive work with unknown estimated consumption, while critical essential work is intentionally exempt. Positive fractional model energy rounds up; no per-module watt attribution is claimed.
- KL7 diagnostic collects fresh public Android available-memory and threshold alongside thermal, memory-low and saver at each of three requested foreground ticks; it exercises actual GPU compute/raster and private I/O repeatedly through one coordinator with a **diagnostic-only 120ms GPU callback-wall quota** based on the owner's previous ~113/117ms whole-callback observation. Driver device/pipeline lifetime is still per invocation, not reused. This test does not prove power savings, stable gaming frame pacing, actual GPU utilization or OS-wide governor changes.
- Automated cross-platform host/Android/iOS qualification and updated APK must be evidenced by a completed CI run. Post-change physical device execution: **NOT TESTED**. Android/iOS process crash containment, complete cross-OS thermal/GPU APIs, GPU resource persistence, per-module energy measurements and sustained gameplay remain outside proven scope; no 100% claim.
