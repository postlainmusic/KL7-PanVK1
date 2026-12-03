# POSTLAIN | Foundation Core + Core Controllers

Current scope: two independent C++20 static libraries, no Launcher, APK, EXE, Experience, GPU driver or distribution.

## Foundation ABI

- ABI 1.0: frozen C99 function table, legacy synchronous events, config strings, borrowed services and task FIFO.
- ABI 1.1: tracked task IDs/status/result, pending cancellation, typed-event schema validation and config erase.
- ABI 1.2: typed bool/int64/float64 config values, versioned service registration and outstanding-loan protection, cooperative task-cancellation requests, quiescent unsubscribe and logger clear.
- ABI 1.3: opt-in bounded 1–16-worker execution with default one-worker FIFO preserved, stable queued priority 0–3, non-cancelling timed waits and runtime snapshots. No hidden adaptive threads or telemetry.
- ABI table is append-only. `plf_get_api(1,0)`, `plf_get_api(1,1)` and `plf_get_api(1,2)` advertise exact prior sizes. New consumers check both minor and `struct_size`.
- Foundation owns generic portable mechanisms; Controller decisions live in `postlain_controller`. SDK is header-only and only calls the public C ABI.

## Build / qualification

```sh
cmake -S . -B out/core -DCMAKE_BUILD_TYPE=Debug -DBUILD_TESTING=ON
cmake --build out/core --parallel
ctest --test-dir out/core --output-on-failure
python3 -m unittest discover -s tests/engineering_quality -v
python3 tools/automation/dependency_guard.py --repo . --json
python3 tools/automation/repository_intelligence.py --repo . --all --json
```

Callback user data, service objects and buffer pointers are explicitly owned by the caller; callbacks can reenter nonblocking APIs. A task must cooperate with cancellation. Borrowed service tokens prevent versioned unregister but do not own underlying memory. Context destruction and in-flight operations still require externally serialized shutdown. Do not destroy from callbacks. No storage persistence, telemetry, hidden network, OS privilege or device-specific code is included.

**Foundation ABI 1.3: engineering upgrade qualified 100% for the accepted scope.** [GitHub Actions #47193071112](https://github.com/postlainmusic/postlain_launcher/actions/runs/47193071112) tested commit `9a4c80e1c8f8f204127aaf85d8689460dca92ac0` (implementation commit `b9f20f11b69efa45d6bcd9389aec06037f626e4f`). **9/9 jobs PASS**: GCC and Clang on Linux, Windows MSVC, macOS AppleClang, Android ARM64 NDK and iOS ARM64 static cross-compilation, ASan/UBSan, TSan and offline repository/dependency checks. GCC/Clang each passed 7/7 CTests and the 15-repeat concurrency regression gate. ABI 1.0–1.2 table views retain their frozen sizes, while ABI 1.3 adds the opt-in scheduling and observability interface. No-op rebuild samples on CI runners: **GCC 0.004539 seconds**, **Clang 0.007999 seconds**; single samples, not a speed-up claim. More workers do not necessarily improve all workloads: benchmark against real workloads before selecting a configured worker count.

**DEVICE NOT TESTED:** physical Android/iOS devices and runtime deployment are separate validation stages, excluded from engineering 100% per project rules. Cross-compilation is not device execution. Source-level ABI/CI validation does not establish binary parity across all platforms or claim zero bugs. The qualification workflow was intentionally temporary and removed after this successful run. See ADRs and PLOG; consult `docs/rules/AGENT_RULES.md`, `docs/rules/PROJECT_RULES.md` and component rules.

### Runtime resource policy

Foundation contexts do not start worker threads until tasks arrive. A burst can grow the pool up to its configured cap; idle threads retire after a 750ms grace period, and later tasks restart them. Live-worker counts are available through the existing `runtime_stats` ABI 1.3 field. Workers block on a condition variable instead of spinning. There is no dynamic platform-level CPU affinity or system temperature control: Controllers select capacity/policy, Foundation only executes bounded work. The direct C ABI and existing bounded deque/allocator remain in place; dedicated memory pools require measured benefit before inclusion.

### On-demand runtime qualification (2026-12-04)

[GitHub Actions #47196005787](https://github.com/postlainmusic/postlain_launcher/actions/runs/47196005787), tested source commit `c08c1075b4b1d74b13109a01abb1bd319c92d61d`: **10/10 jobs PASS**. GCC/Clang each 7/7 native CTests plus 15-repeat regressions; MSVC, AppleClang, ASan/UBSan, TSan, Android/iOS ARM64 cross-build, offline intelligence and same-runner frozen ABI 1.3 differential measurement also passed. No-op build: GCC 0.004351s, Clang 0.006222s (runner samples).

| Same Ubuntu runner; single sample | Eager ABI 1.3 baseline | Lazy adaptive build |
|---|---:|---:|
| 1,200 empty contexts create/destroy | 256.535ms | 0.215ms |
| Process threads at idle (including main) | 5 | 1 |
| Resident memory after cold test | 3,996 KiB | 3,640 KiB |
| 16,384 warm no-op tasks | 9.130ms | 11.157ms |
| Process CPU consumed while idle 1,200ms | 0.033ms | 0.031ms |

**Tradeoff, not a universal speed win:** cold context cost and idle thread count improve, while this tiny-task throughput microbenchmark is about 22% slower. Values are one run, not robust universal device figures. CPU-idle benefit was not established, since both implementations already park workers. Do not claim a throughput uplift, battery gain or optimal task scheduling without workload-specific profiling. Dedicated memory pools were not added, because no allocation/reuse benchmark justified them.
