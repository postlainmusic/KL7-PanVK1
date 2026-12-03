# POSTLAIN | Foundation Core + Core Controllers

Current scope: two independent C++20 static libraries, no Launcher, APK, EXE, Experience, GPU driver or distribution.

## Foundation ABI

- ABI 1.0: frozen C99 function table, legacy synchronous events, config strings, borrowed services and task FIFO.
- ABI 1.1: tracked task IDs/status/result, pending cancellation, typed-event schema validation and config erase.
- ABI 1.2: typed bool/int64/float64 config values, versioned service registration and outstanding-loan protection, cooperative task-cancellation requests, quiescent unsubscribe and logger clear.
- ABI 1.3: opt-in bounded 1–16-worker execution with default one-worker FIFO preserved, stable queued priority 0–3, non-cancelling timed waits and runtime snapshots. No hidden adaptive threads or telemetry.
- ABI table is append-only. `plf_get_api(1,0)` and `plf_get_api(1,1)` advertise exact prior sizes. New consumers check both minor and `struct_size`.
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

**The prior Foundation ABI 1.2 scope passed its acceptance gates. ABI 1.3 is a NEW upgrade and is not qualified by that previous run.** The final verified CI run [#47190614922](https://github.com/postlainmusic/postlain_launcher/actions/runs/47190614922) tested commit `b682ad8f454ba78d15f96267e0f40ff7c53228b6` and passed **9/9 jobs**: Linux GCC, Linux Clang, Windows MSVC, macOS AppleClang, Android ARM64 NDK cross-compile, iOS ARM64 cross-compile, ASan/UBSan, TSan and offline repository/dependency tooling. GCC and Clang passed 6/6 native CTests plus the 15-repeat regression gate. The final no-op build samples were 0.005419 seconds (GCC) and 0.006999 seconds (Clang), on CI runners only; no speedup is claimed. Native 1.0/1.1 legacy ABI layout and 1.2 appended table were checked by tests.

**DEVICE NOT TESTED:** physical Android/iOS devices and runtime deployment are separate validation stages, excluded from engineering 100% per project rules. Cross-compilation is not device execution. Source-level ABI/CI validation does not establish binary parity across all platforms or claim zero bugs. The qualification workflow was intentionally temporary and is removed after this successful run. See ADRs and PLOG; consult `docs/rules/AGENT_RULES.md`, `docs/rules/PROJECT_RULES.md` and component rules.
