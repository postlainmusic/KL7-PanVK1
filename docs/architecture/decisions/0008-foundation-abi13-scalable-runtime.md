# ADR 0008: Foundation ABI 1.3 opt-in scalable execution

Status: Source implementation. Qualification: pending independent build, ABI and cross-platform tests.

The v1.3 append-only table preserves the exact ABI 1.0, 1.1 and 1.2 structure sizes and behavior. Legacy context creation retains one FIFO worker, 256 pending and 512 tracked tasks. Optional context_create_ex selects 1–16 workers and bounded capacities (up to 4096 pending / 8192 tracked). No implicit extra threads, network, telemetry or OS dependencies.

Priority 0–3 reorders only queued tracked tasks, FIFO per priority; parallel callbacks may complete out of order. Worker callbacks must be independently thread-safe. Timeouts return PLF_TIMEOUT without cancelling work. Runtime stats are explicit lock-protected snapshots. Partial thread-start failures join started workers. Self-wait on any pool worker is rejected. Synchronous event dispatch isolates callback exceptions and still attempts remaining subscriptions.

Qualification requires C ABI 1.0–1.3 layout/negotiation, multi-worker and ordering tests, C++ SDK tests, GCC/Clang/MSVC/AppleClang, ARM64 Android/iOS cross-compilation and sanitizer evidence. Device testing is separate. No performance improvement may be claimed without a comparable benchmark.
