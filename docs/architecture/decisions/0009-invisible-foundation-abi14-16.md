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

## Follow-up scheduler hot-path qualification (2026-12-04)

Source commit `40920d5687a8c5a3581dab594e9943fd82514bdf`, [CI run #47203814120](https://github.com/postlainmusic/postlain_launcher/actions/runs/47203814120), **10/10 jobs PASS** with source code on Linux GCC/Clang (11/11 native CTests, 15x repeat), Windows MSVC and macOS native, Android/iOS ARM64 static cross-builds, ASan/UBSan, TSan, repository intelligence and controlled differential benchmark. ABI append-only views unchanged 1.0–1.6.

The improved scheduling path now immediately dequeues from the already priority-ordered queue when fairness is disabled; it also skips pending-peak bookkeeping on submissions and idle delay recomputation unless Controllers opt into an adaptive range. No new runtime background work, workers, ABI functions or external dependencies were added.

Same runner, 9 warmed samples, 4096 empty tasks each: frozen accepted ABI 1.6 median **2.963ms** vs tuned **2.803ms** (approximately **5.4% quicker**). Single 16,384-task sample: 13.473ms vs 12.668ms. This meets the narrowly defined steady-state microtask comparison on this run, but not real workload performance or across-device guarantees. Remaining deficits: realistic Controller workload profiling and contention measurement, coverage-guided fuzzing, explicit fault injection, automatic compaction and independently verified full 15-phase acceptance. Do not relabel those as completed. Temporary CI workflow removed after qualification.

## Follow-up reliability and task completion fast path (2026-12-04)

Implementation changes: merge the ordinary worker task-result and idle-transition updates into a single context-lock critical section; preserve a separate callback-outside-lock failure-log path and multiwaiter `notify_all`. Guard `runtime_trim` against exception escape across its `noexcept` C ABI on allocation failure. Expand stress qualification with a blocked failure-log callback, a deterministic fuzz smoke corpus, and a libFuzzer entry point. **Commit is not yet CI-validated and has not run coverage-guided fuzz campaigns; these are required before claiming completion.** Project rules forbid creating workflows without specific owner approval, so this implementation does not add or revive GitHub Actions. DEVICE NOT TESTED.

### Best-effort metadata reclamation

On the last idle worker retirement, empty bookkeeping maps for tracked tasks, event in-flight counts and service loans release their unused buckets. Nonempty maps, unreleased tracked records and borrowed services remain untouched. This is opportunistic (no background worker, no hard memory target); retired thread-slot storage and the task deque remain allocated until explicit trim or destruction. Unmeasured changes are NOT certified as a performance or RSS improvement. Build/CTest/CI still NOT RUN for this change.

### Multi-producer synthetic performance gate

Added an opt-in Linux runner benchmark covering four producers, four workers and 3072 short CPU tasks per sample, seven repeats with median/min/max. Both accepted baseline and candidate can use the same benchmark executable against their respective C ABI libraries. It is synthetic contention evidence, **not** a substitute for representative Controller integration or device tests. New benchmark and latest source are NOT RUN on CI at this time.

## 2026-12-04 | Owner-authorized qualification results
[CI #47256125841](https://github.com/postlainmusic/postlain_launcher/actions/runs/47256125841) on 4a0e84ea2f785bc0181a62f05dc0390bd47ba08e: 11/11 jobs PASS; GCC 12/12 CTests and repeat15 PASS; ASan/UBSan/TSan, native Windows/macOS and Android/iOS cross-build PASS. Coverage-guided fuzz: 20000 runs, cov 1229, no reported failure (bounded campaign, not full coverage). Same-runner baseline 01715ef vs candidate: warm median 1.464 -> 1.301 ms; 16384 tasks 6.092 -> 5.543 ms; multi-producer median 7.564 -> 7.651 ms (no demonstrated improvement); process RSS 3776 -> 3752 KiB; idle threads 1 including main. Arena timing 0.683 -> 0.725 ms. No universal performance claim. Deterministic fault injection and representative workloads remain unverified; DEVICE NOT TESTED. Temporary workflow removed in this documentation-only cleanup.
