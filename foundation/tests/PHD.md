# Foundation tests map

- `abi_legacy_test.c`: standalone frozen C99 ABI 1.0 consumer.
- `abi_test.c`: ABI 1.1 C client and frozen 1.0–1.6 negotiation checks.
- `qualification_test.cpp`: task cancellation, typed config, service loans, events and callback quiescence.
- `runtime_test.cpp`: ABI 1.3 compatible four-worker concurrency, timeouts, stable priorities, statistics, fault isolation and SDK.
- `sdk_test.cpp`: C++20 facade, move lifetime and multithread task producers.

Compilation and device tests are distinct acceptance gates.

- `runtime_test.cpp` additionally checks zero-worker cold start, adaptive burst spawning, bounded idle retirement and reactivation after retirement.

- `benchmark.cpp`: standalone comparative ABI 1.3 Linux-runner harness for cold context creation, idle thread/CPU/RSS samples and bounded task throughput. Measurement only, no arbitrary pass threshold or new default build target.

- Differential benchmark warms up task execution before timing 16,384 no-op tasks, separating one-time worker startup from steady-state scheduling.

- `policy_test.cpp`: ABI1.4 resource caps, metrics, fair priorities, bounds and repeated 20-cycle idle retirement/reactivation regression.

- Policy test enables metrics explicitly and verifies invalid flag rejection and tracked-queue backpressure accounting.

- Comparative benchmark includes 50k pairs of long-key config/service lookups and 10k single-listener events, against frozen ABI1.3.

- `stress_test.cpp`: deterministic ABI1.4 six-producer contention/cancellation, 7-listener inline event spill + exception isolation, randomized long-key config state model, buffer alignment and OOM rejection. Covered by CTest and sanitizers.

- `lifecycle_test.cpp`: ABI1.5 frozen table negotiation, dormant/active/quiescent transitions, unsafe trim rejection, retained tracked result/config/service state and 30 worker trim/restart cycles.

- `arena_test.cpp`: ABI1.6 frozen table, aligned bounded scratch allocation, exhaustion/no-offset-corruption, reset reuse and move-only SDK ownership.
- Comparative benchmark optionally measures 262,144 malloc/free vs 262,144 aligned arena allocations in the same candidate process; not a universal proof.

- Frozen ABI microtask throughput benchmark continues to cover the default strict FIFO path; opt-in policy fairness remains validated by policy_test.cpp.

- Differential benchmark reports nine warmed task samples per candidate (4096 no-op tasks each), sorted min/median/max, separating runner jitter from single cold-sample timing.

- `stress_test.cpp` also verifies a slow failure-logger callback prevents idle completion while task-result waits can observe the error. `fuzz_abi.cpp` provides a bounded, offline, deterministic CTest seed smoke harness (1024 generated cases) plus a separate libFuzzer-compatible `LLVMFuzzerTestOneInput` entry point for explicit coverage-guided campaigns.

- Existing runtime, policy and lifecycle CTests exercise post-retirement tracked-task, service and event semantics; a new multi-producer measured benchmark complements no-op throughput samples.

- The optional comparative benchmark now includes seven fresh-context multi-producer samples: four concurrent submitters, four workers, 3072 short input-dependent CPU tasks per sample, median/min/max; it measures total task dispatch and producer contention, not a real Controller workload.
