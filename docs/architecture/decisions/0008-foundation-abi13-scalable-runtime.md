# ADR 0008: Foundation ABI 1.3 opt-in scalable execution

Status: Accepted for the ABI 1.3 engineering scope, 2026-12-04. Device validation remains separate.

The v1.3 append-only table preserves the exact ABI 1.0, 1.1 and 1.2 structure sizes and behavior. Legacy context creation retains one FIFO worker, 256 pending and 512 tracked tasks. Optional context_create_ex selects 1–16 workers and bounded capacities (up to 4096 pending / 8192 tracked). No implicit extra threads, network, telemetry or OS dependencies.

Priority 0–3 reorders only queued tracked tasks, FIFO per priority; parallel callbacks may complete out of order. Worker callbacks must be independently thread-safe. Timeouts return PLF_TIMEOUT without cancelling work. Runtime stats are explicit lock-protected snapshots. Partial thread-start failures join started workers. Self-wait on any pool worker is rejected. Synchronous event dispatch isolates callback exceptions and still attempts remaining subscriptions.

Qualification evidence: GitHub Actions [run #47193071112](https://github.com/postlainmusic/postlain_launcher/actions/runs/47193071112), commit `9a4c80e1c8f8f204127aaf85d8689460dca92ac0`: **9/9 jobs PASS**. Linux GCC and Clang each 7/7 native tests, repeated 15 times; Windows MSVC and macOS AppleClang native tests; Android ARM64 NDK and iOS ARM64 static cross-builds; ASan/UBSan and TSan; repository intelligence and dependency guard. No-op rebuild: GCC 0.004539s, Clang 0.007999s, observed samples only. Repository intelligence passed with advisory warnings for optional unmanaged PHD inventories and version bump; compiler ABI tests were run independently. The checkout action deprecation and Android NDK CMake policy warnings do not affect native acceptance.

The implementation is accepted for the approved runtime upgrade; **DEVICE NOT TESTED** (not part of the engineering 100% criterion). No claim of universal optimality, workload-specific throughput gain, binary parity across hardware or verified device behavior. Do not expand worker counts without measurement and caller intent. Temporary workflow is removed after qualification.

## On-demand worker lifecycle optimization (2026-12-04)

Context creation now initializes only data structures, zero threads. Worker count grows as pending tasks require additional parallelism and is capped by the existing configured count; threads wait without polling and retire after 750ms idle. Retired slots are joined before reuse. `runtime_stats.worker_count` reports live workers (0 before first task or after all retire). This preserves C ABI table layout but intentionally changes startup/lifecycle behavior and the runtime meaning of worker count from eager to live. The std::deque task queue and allocator APIs remain unchanged until microbenchmarks justify new memory pooling; no global memory cache is introduced. No extra background monitoring threads or Android-specific code.

## Measurement protocol

Use the same Ubuntu runner to compile a frozen ABI 1.3 baseline (`485633f0`) and the optimized implementation with the same toolchain and C99/C++ ABI contract. The standalone `foundation/tests/benchmark.cpp` program records 1200 empty context create/destroy operations, 16384 warmed no-op FIFO tasks, Linux `/proc` thread counts at idle, process CPU consumed during 1200ms idle, and resident-memory observations. Values are samples, not universal speed or battery claims; task throughput regressions must be reviewed separately before inferring a gain.

## Lazy-runtime qualification and measured tradeoffs

[Run #47196005787](https://github.com/postlainmusic/postlain_launcher/actions/runs/47196005787) on source commit `c08c1075b4b1d74b13109a01abb1bd319c92d61d` passed all 10 jobs, including cross-platform tests, ASan/UBSan, TSan, ABI legacy regression, 15-repeat GCC/Clang CTests and baseline comparison. On the same Ubuntu runner, the frozen eager baseline and lazy candidate respectively measured: 1200 cold contexts 256.535ms vs 0.215ms; idle thread count including main 5 vs 1; RSS 3996KiB vs 3640KiB; 16384 warmed no-op tasks 9.130ms vs 11.157ms; 1200ms idle process CPU 0.033ms vs 0.031ms. Sample-to-sample variance and actual device load remain unknown. The microtask throughput regression is a real observed tradeoff; do not advertise a universal performance or battery gain. Preserve the baseline performance reference for future policy tuning. No global allocator pool, platform integrations or extra production libraries were introduced. Temporary CI workflow removed after acceptance.
