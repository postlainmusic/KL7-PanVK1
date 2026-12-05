# KL7 diagnostic fixture
Temporary-purpose Android APK harness, not Launcher. JNI exercises real native runtime and synthetic reconciliation; no permissions or network. Copy report manually.

- v2 Android Intelligence fixture (package `com.postlain.kl7intelligence`) uses only public Android SDK/NDK APIs for actual battery, PowerManager thermal severity, MemoryInfo, display, notification/overlay/usage permissions, Vulkan device identity and app-private free space. Explicit one-shot native CPU/peak RSS measurements and 50,000 synthetic Controller cycles with sampled latency quantiles. Reports are local and manually copied. No background service, telemetry upload, root or OS tuning.

- v2 APK Gradle debug build qualified in [CI #47291364567](https://github.com/postlainmusic/postlain_launcher/actions/runs/47291364567). Artifact `POSTLAIN-KL7-Intelligence-v2-APK` ID 15818899521 exists; physical v2 test is pending.

- v3 adaptive fixture: displays MemoryInfo threshold/lowMemory and separates 50k synthetic reconcile CPU time from a dedicated short quiescent measurement before Controller feedback; includes eligibility reason flags. No hidden permission, background service or device-specific tuning.

- v3 adaptive APK qualification: [CI #47294308698](https://github.com/postlainmusic/postlain_launcher/actions/runs/47294308698) 10/10 jobs PASS, artifact `POSTLAIN-KL7-Adaptive-v3-APK` ID 15821906715. Physical device v3 execution not tested.

- v4 active diagnostic: opt-in bounded 2M-operation CPU workload, process sample before/after, RSS/optional procfs I/O deltas and explicit Controller feedback projection. No GPU utilization or process-isolation claim. Physical KL7 v4 test pending.

- v4 Active source qualification [CI #47295906355](https://github.com/postlainmusic/postlain_launcher/actions/runs/47295906355): 10/10 PASS, 24/24 CTests twice, APK `POSTLAIN-KL7-Active-v4-APK` artifact ID 15821063639. Physical KL7 v4 test pending.

- v5 thermal-aware diagnostic: test explicit admission before active optional workload, skip CPU stress when Android thermal severity >= 3, report interactive/optional policy separately. Device v5 not tested yet.

- v5 thermal admission qualification: [CI #47297468969](https://github.com/postlainmusic/postlain_launcher/actions/runs/47297468969), 10/10 PASS, 24/24 CTests twice, `POSTLAIN-KL7-Thermal-v5-APK` artifact ID 15821524594. Physical v5 KL7 test pending.

- v6 performance fixture: 3 paired warm-up/control-vs-Controller runs (52k cycles each) with per-run latency percentiles, control clock baseline and test-thread CPU/wall; on-demand Android admission before BOTH synthetic and active CPU stress, refreshed again at active boundary; fail-closed age <=500ms using System.nanoTime origin and native monotonic clock; thread-only CPU separated from process aggregate. CI/device validation pending.

- v6 Performance source qualification: [CI #47299741510](https://github.com/postlainmusic/postlain_launcher/actions/runs/47299741510), 10/10 jobs PASS, GCC 24/24 CTests twice, `POSTLAIN-KL7-Performance-v6-APK` artifact ID 15823557199. Fresh Android SDK sampling protects optional benchmark/CPU stress; real KL7 v6 validation not yet performed.

- v7 fixture: optional thermal-gated Vulkan 4KiB transfer, fence completion, GPU timestamp if advertised, process I/O rate, explicitly accounted fixture-owned allocation. Physical execution not yet tested. Not a GPU throughput benchmark or Runtime allocation accounting.

- v7 CI qualification: [#47301904382](https://github.com/postlainmusic/postlain_launcher/actions/runs/47301904382) 10/10 jobs PASS and native 24/24 CTests twice. Artifact `POSTLAIN-KL7-Deep-v7-APK` ID 15825145453. PHYSICAL KL7 v7 DEVICE NOT TESTED.

- Ultimate v8 fixture (device pending): after v7 checks it creates a caller-driven Ultimate session, refreshes Android thermal/memory state, runs a bounded optional CPU callback under admission, checks tracked 2KiB allocation and release, prints session snapshot and clean shutdown. v8 versionCode 8/versionName 8.0-ultimate. This is integration, not real sustained autonomous OS adaptation.

- Ultimate v8 diagnostic now uses `plu_alloc` and `plu_free` on real 2048-byte heap payload (not just manual ledger reports); still does not instrument unrelated Runtime/JVM allocations.

- Ultimate JNI contract correction: Java now supplies the exact observed System.nanoTime timestamp plus its app-private cache directory; native signature matches both arguments. Ultimate v8 diagnostic gates a real 64KiB cache write/read behind optional work admission and reports integrity/timing without claiming raw storage throughput.

- Ultimate integration fixture (device pending after this source change): Java owns a session and forwards Android PowerManager thermal events, ComponentCallbacks2 memory/trim events and foreground/background lifecycle through JNI, with explicit close on Activity teardown. A managed native scratch workload reports per-callback wall/thread CPU timing. BatteryManager public current and ACTION_BATTERY_CHANGED voltage feed the portable battery-power provenance calculation. All readings may be UNKNOWN; no root, tracking service, or OS-wide actuation.

- GPU compute integration: SDK thermal/memory/power observation refreshed at the exact optional compute boundary. Query-only Vulkan compute capability; if fresh admission RUN, dispatch the embedded, validated 256-invocation shader, verify 1024 bytes and report fence/timestamp with explicit provenance. Never run shader under stale or thermal-unsafe admission. Device result pending.

- GPU offscreen raster diagnostic: query graphics queue/RGBA8 render capability, refresh public Android thermal/memory admission, draw a 64x64 image using real GPU vertex+fragment pipeline, verify 4096 RGBA8 pixels after GPU-to-host copy, report fence wall with explicit NOT display FPS provenance. Device validation pending.

- Unified integrated KL7 fixture: original diagnostics remain independently verifiable, and an additional one-shot Coordinator tick now routes CPU scratch, actual Vulkan compute, actual Vulkan offscreen graphics, and app-private I/O in **one admission loop**, after refreshing the Android SDK thermal/memory snapshot. Java JNI passes public battery current/voltage and level for one-shot conservative energy context; memory-headroom threshold comes from the device's ActivityManager threshold. Outputs distinguish callback correctness from SDK unavailable/fault status and never claim display FPS or GPU power savings. Physical execution of this new integration is DEVICE NOT TESTED until the owner sends a new log.

- KL7 diagnostic uses refreshed SDK thermal/power-save/available RAM and threshold on each of three foreground real-work coordinator ticks; results expose feedback and GPU lane deferral. GPU 120ms callback cap is a test policy derived from prior KL7 callback observations, not presentation FPS or measured GPU power.

## EE Diagnostic v10, owner request 2026-12-05

- `ee_diagnostic.cpp`: separate `libeediagnostic.so`, real native EE 1.1 / Bridge 1.1 / Composition 1.0 integration on one worker owner-thread, real `ANativeWindow_fromSurface` from Android SurfaceView, Vulkan WSI attempted, CPU scene rendering + transfer-present, scene graph 32–500 nodes, focus, motion, real PCM16 AAudio output, host vibration callback, Android thermal/power-save/memory sample, evidence-based qualification and fault/recovery of EE kernel.
- `src/main/java/com/postlain/kl7probe/EEDiagnosticActivity.java`: standalone foreground EE Lab activity with individual 01–12 and Run All selection, SurfaceView, physical key/touch capture, Cancel, Copy JSON, Export JSON to user-chosen Storage Access Framework document, Share JSON; no hidden background work or network.
- `src/main/java/com/postlain/kl7probe/MainActivity.java`: legacy platform benchmark retained; new explicit EE Lab entry point.
- `CMakeLists.txt`: PIC-enabled native builds and the independent `eediagnostic` JNI target linked to all six EE/Core layers. Original `kl7probe` remains.
- `build.gradle`: diagnostic APK versionCode 10, min API 26 for real AAudio, arm64-v8a; app upgrade ID unchanged.
- `src/main/AndroidManifest.xml`: VIBRATE normal permission used ONLY for explicitly triggered on-device haptic tests; no network, overlay, storage, usage-access or root permission.
- Metrics must be read with provenance: `measured_loop_fps` is app loop throughput including CPU raster, NOT GPU shader FPS/physical display refresh; GPU acquire/submit/present measured as CPU wall only, GPU timestamp not measured. Android thermal status is OS severity not Celsius. Battery electrical observations are battery-terminal estimates not app/GPU consumed power. Input is marked NOT_MEASURED unless user physically taps/presses during stage 06. Stage 12 recovery uses real EE fault lifecycle but host-only reattached surface, not physical Vulkan driver-loss recovery. Hardware paths may legitimately report NOT_MEASURED.
- APK is for explicit KL7 owner device testing; no claim of actual TECNO KL7 frame rate/audio/motor until user supplies real JSON. No auto-upload. The user controls exporting or sharing data.


**Verified diagnostic APK (2026-12-05 local):** [GitHub Actions #47409713219](https://github.com/postlainmusic/postlain_launcher/actions/runs/47409713219) succeeded. The real Android Gradle `assembleDebug` produced debug-signed `KL7Probe-debug.apk` (versionCode 10, `com.postlain.kl7intelligence`, API 26 minimum, target 34, arm64), with both `libeediagnostic.so` and `libkl7probe.so`. Android APK Signature Scheme v2 verification PASS and ZIP integrity PASS. SHA256: `beefac5c531f5738262983a98b055965a541c366fd62bd0727e739be5bbabffd`. Actions artifact: `POSTLAIN-EE-KL7-Diagnostic-v10-APK`, ID `15880926826`, 30-day retention. Initial compilation failed due to a missing key parameter in `ple_api_v1.state_get` and was repaired; final APK build PASS. **Physical TECNO KL7 execution: DEVICE NOT TESTED.** No real device FPS, rendering, audio, haptic or thermal conclusions have been drawn.

## EE Peak Diagnostic v11 (2026-12-05)
- Version 11.0-ee-peak-gpu: 180 active scene frames opt into actual Vulkan instanced geometry, monitor driver GPU timestamp/CPU fallback and refuse to count stale static-cache frames toward the active benchmark.
- Stage 05 compares 32/128/256/500 nodes CPU and Vulkan-instanced scene wall times, preserving previous CPU baseline.
- Stage 06 listens for actual Android D-Pad, touch and joystick analog for 5 seconds with a condition-variable event wake; no synthetic input latency pass.
- Stage 09 reports real underruns and fails when nonzero. Stage 12 enforces real 60 FPS frame budget instead of permissive v10 100ms threshold; overall JSON verdict is propagated.
- No manufacturer GPU FPS or sound quality improvement asserted before v11 is physically run by the owner.

## EE Final v12, 2026-12-05

- Real device v11 baseline: 59.528 FPS active 60 FPS loop; 180/180 native Vulkan frames; CPU composition P95 216,846ns; GPU timestamp P95 4,284,307ns. Audio 6 underruns and stage 12 failed strict audio qualification. Input P95 1,426,186,693ns was contaminated or unusually delayed; evidence did not isolate why.
- v12 `ee_diagnostic.cpp`: event sampling only while Interaction stage is actively collecting; clear stale queue on entrance, reject stale events, report actual 50ms queue P95 gate, retain real event counts. Visual stage moves scene every frame, computes actual framebuffer sample fingerprint and measures software fallback instead of cached 385ns. Sonic stage maintains an audio ring high watermark for 600ms with real AAudio playback counters; reads final post-stop stream counters and fails if underrun remains. RunAll still covers 12 stages with fail-closed overall verdict and local JSON export.
- v12 `experience/composition`: PCM sample cursor and UTF-8 bitmap atlas decoding, preserve button labels. Bridge AAudio callback uses two segment copies, starts from half ring, captures last callback results after shutdown. Driver GPU instancing unchanged.
- Source revision `c9323f737e4a9e48df836fc4d757c90c4b9bc241` full qualification: [GitHub Actions #47418445173](https://github.com/postlainmusic/postlain_launcher/actions/runs/47418445173) SUCCESS, 46/46 CTests PASS across all six native targets, 20 engineering-governance regression tests PASS, dependency guard PASS, repository intelligence PASS, Android arm64 JNI and Gradle `clean assembleDebug` PASS, ZIP integrity and APK v2 signature PASS. APK package `com.postlain.kl7intelligence`, versionCode 12, versionName `12.0-ee-final-qualification`, minSdk 26, targetSdk 34, 3,904,871 bytes, SHA-256 `1c630a5da5acc9a311d645bde3a27d02bd0b602346b8f3e214a1aaf2051fe37f`. Artifact `POSTLAIN-EE-Final-v12-KL7-APK` ID `15884299056`. Source and CI qualify build/integration, but v12 KL7 physical FPS, audio underrun reduction, user-perceived visuals and actual input latency are NOT MEASURED until the owner runs v12.
- v12 hardware performance and underrun removal are **NOT YET OBSERVED**. Do not count CI PASS as all 12 on-device stages passing.

## 2026-12-05 | KL7 Framework v14 coverage (source, pending CI/device)
- Same `com.postlain.kl7intelligence` APK and existing EE/Core screens, no new Launcher shell or permissions.
- `framework_coverage.hpp` generated from the exact 186 item IDs/titles and 33 domain names in `docs/framework/MASTER_PROGRESS.md`, plus 26 native C ABI getters in `framework/CMakeLists.txt`. These are **source mappings**, not 186 accepted tests.
- `framework_diagnostic_extended.cpp` checks all 26 actual linked native ABI getter/version/struct contracts, maps each of 33 domains, executes one local catalog/search mutation and a bounded 256-iteration Resource lifecycle CPU latency sample. All outputs retain `NOT_MEASURED` for individual checklist acceptance; no invented 33/33 feature completion.
- Existing nine on-device behavior probes and five provider BLOCKED statuses retained. Zero background telemetry, network, payment, cloud deployment or OS privileges. Whole-process RSS and sampling cost are explicitly distinguished from Framework-only overhead. Android physical results require new owner JSON.

## 2026-12-05 | Framework v15 native policy probes
- Added framework_diagnostic_policy.cpp, real local native C API tests for Reliability fault recovery and unauthorized injection, Orchestration consent/network/revision/cost, Distribution missing cryptographic verifier, Social consent/expiry, Governance production payment rejection, Integration missing app host.
- These are bounded, in-memory Android native behavior checks, not external identity, provider, payment, or network E2E. No newly accepted 186 checklist criteria are asserted.
