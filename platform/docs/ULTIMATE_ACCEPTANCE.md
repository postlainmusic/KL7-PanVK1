# POSTLAIN Platform Runtime Ultimate | Acceptance ledger (2026-12-04)

This is the precise engineering acceptance record, not marketing. The platform
library and its caller-driven orchestration engine are built and CI qualified;
this does NOT certify the full 14-part Ultimate vision as complete. Physical
device testing of the new Ultimate session and I/O workload has not happened.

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
| GPU Intelligence | Vulkan physical GPU discovery; actual KL7 v7 physical transfer 4 KiB, timestamp and fence PASS | Not shader compute, graphics rendering, GPU load, frequency or battery energy |
| Memory Intelligence | Allocator-backed `plu_alloc/plu_free` heap tracking with budget, pointer validation and leak-safe destroy, CI PASS | Counts explicit owned heap payload only, not overhead, whole Runtime/JVM or foreign allocations |
| I/O Intelligence | Public Android bounded 64 KiB app-private cache read/write/verify/unlink compiled into APK | New I/O callback DEVICE NOT TESTED; page-cache time is not flash bandwidth, fsync or saturation |
| Thermal | Caller-driven fresh observation gate, severity tiers, cooldown/hysteresis, critical/optional distinctions | No persistent OS thermal event subscription or automatic OS throttling |
| Energy | Battery/charging and PowerManager saver observations; conservative advisory conservation tier | No watts, clocks or per-module power attribution; no privileged DVFS controls |
| Adaptive work | Stateful RUN/REDUCE/DEFER session; epoch quotas, deadline, memory limit, provenance and callback result metrics | All work must be explicitly hosted through session; no external process/game control |
| Event engine | Synchronous lifecycle foreground/background/shutdown and observation events; no background threads | Android host must wire actual OS callbacks to session; no permanent listener in library |
| Fault isolation | Callback exceptions/status contained; failed units observed; checked memory and shutdown | Cannot preempt hung arbitrary native callback; no process sandbox or crash containment |
| Compatibility | Public Android SDK/NDK Vulkan and memory probing | Windows/macOS/iOS/Linux/Web production adapters not implemented |
| Platform SDK | C ABI callable from C99 and C++; separately versioned Ultimate ABI 1.1, Platform ABI 1.0 preserved | No complete published SDK examples for every platform |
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
- Physical KL7 v7 GPU transfer and timestamp PASS is independent of v8.
- **POSTLAIN Platform Runtime Ultimate end-to-end production acceptance: NOT
  ACHIEVED.** CI acceptance of this source milestone: PASS. Do not label
  the full vision 100% until missing implementations and qualifying tests exist.
