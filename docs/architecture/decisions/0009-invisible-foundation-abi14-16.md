# ADR 0009: Invisible Foundation ABI 1.4–1.6

Status: Engineering mechanisms and their qualification gates accepted on 2026-12-04; **15-phase master plan as a whole NOT verified 100%**.

## Contracts and boundaries

Foundation is a portable C++20 static library separate from Controllers. Controllers own orchestration and workload policy. Foundation C99 ABI remains append-only and exposes frozen negotiated table prefixes 1.0–1.5 with ABI 1.6 latest; the legacy context has a single FIFO worker maximum and initializes with zero threads. No platform-specific privileged CPU, GPU, battery or thermal controls, persistent telemetry, background diagnostics, product shells, standalone new production core or network access was added.

- ABI 1.4: optional bounded worker/queue/tracked-record budget, variable idle cooldown, priority fairness quantum (strict priority preserved when disabled), metrics flag disabled by default.
- ABI 1.5: on-demand lifecycle snapshot and explicit quiescent-only trim of retired worker slots, empty queue blocks and internal empty map buckets. Tracked results, config and borrowed service registration are preserved. Active tasks/callbacks prevent trimming.
- ABI 1.6: opt-in fixed-capacity scratch arena, one allocation, alignment up to 4096, bump allocation and reset. Arena pointers are caller-owned and invalidated on reset/destroy, not interchangeable with buffer_allocate/buffer_release.

C++20 transparent hash maps avoid temporary string allocations on long-key reads. Event snapshots store up to 4 handlers inline before vector overflow. Worker retirement publishes a post-mutex-unlock atomic join-safe marker to prevent deadlock from joining a worker while holding the context lock.

## Engineering evidence

[GitHub Actions run 47201581281](https://github.com/postlainmusic/postlain_launcher/actions/runs/47201581281), source commit `82e4668138f1f19851e046d1f9829d2cfd9a9ad4`: **10/10 CI jobs PASSED**: GCC/Clang 11/11 CTests each with 15-repeat gate, Windows MSVC and macOS native CTests, Android NDK ARM64 and iOS ARM64 static cross-builds, ASan/UBSan, TSan, engineering quality and dependency/repository intelligence, differential benchmark. No-op build GCC 0.006877s, Clang 0.006125s. No device test; cross-compilation does not validate device runtime.

Differential **single-run** Ubuntu benchmark (baseline lazy ABI 1.3 `b30afa4` -> candidate ABI 1.6): 1200 cold context creations 0.148->0.142ms, idle thread count 1->1, RSS 3772->3744KiB, 50k long-key lookup pairs 2.612->2.139ms, 10k one-listener events 0.497->0.494ms, 16384 warmed empty tasks **6.035->6.317ms (regression ~4.7%)**. Within the ABI1.6 candidate, 262144 allocations compare 2.519ms malloc/free vs 0.700ms resettable arena, with different ownership semantics. Measurements are snapshots not universal device or throughput guarantees.

## Fifteen phase traceability

| Phase | Requested | Delivery status and evidence |
|---|---|---|
| 01 | Performance baseline | Implemented comparative context/idle/lookup/event/task/arena benchmark; single-run samples, broader profiling still missing |
| 02 | Minimal context | Lazy worker-slot allocation, zero worker threads at cold creation; CI verified |
| 03 | Memory optimization | Heterogeneous lookup, inline event snapshots, ABI1.6 optional scratch arena; CI and arena benchmark verified, no automatic generic pooling |
| 04 | Scheduler optimization | Constant-cost priority-zero append, opt-in fairness; **scheduler microtask benchmark target not met** |
| 05 | Synchronization | Worker join-safe retirement and single-worker wake; full contention reduction not quantified |
| 06 | Execution fast path | Long-key lookup/event snapshot optimizations implemented and sampled; task fast path not proven faster |
| 07 | Adaptive workers | Lazy scaling within configured max, min/max workload-derived idle grace via ABI1.4 |
| 08 | Resource budgets | Controller-supplied optional per-context worker/queue/record ceilings, no OS-level enforcement |
| 09 | Intelligent scheduling | Configurable starvation fairness with deterministic tests; work stealing/batch execution **not added without evidence** |
| 10 | Lifecycle | ABI1.5 state snapshots with dormant/active/cooldown/quiescent/stopping; activating phase defined but not observed as separate stable snapshot |
| 11 | Resource reclamation | Explicit quiescent trim, repeated 30-cycle tests; not autonomous compaction |
| 12 | Reliability & recovery | Join-safe worker reuse, cancellation/priority stress, TSan/ASan/UBSan; fault injection/recovery not fully implemented |
| 13 | Observability | Optional ABI1.4 counter snapshots, off by default, no background telemetry |
| 14 | ABI/build optimization | ABI1.0–1.6 frozen C view tests; 2 production libraries unchanged; comparative no-op build timing |
| 15 | Final qualification | 10/10 CI incl 11/11 native tests and 15-repeat, cross-toolchains, sanitizers; **coverage-guided fuzzing, explicit fault injection, realistic product workload, independent device validation not completed** |

The terms "zero cost" and "invisible" are design goals; no system can guarantee literally zero cost or maximum performance for every workload. The initial plan's arbitrary targets and assumptions must not be converted to fabricated acceptance evidence. **Do not claim 100% of every phase or 100% performance**, although delivered ABI 1.4–1.6 mechanism scope passed the applicable automated gates. DEVICE NOT TESTED, excluded by project rules.

This ADR is a stable factual record of the current implementation and gaps. Future algorithm changes must include same-runner repeated benchmarks under realistic Controllers workloads and an explicit regression budget.
