# POSTLAIN | Foundation Core + Core Controllers

Current scope: two independent C++20 static libraries, no Launcher, APK, EXE, Experience, GPU driver or distribution.

## Foundation ABI

- ABI 1.0: frozen C99 function table, legacy synchronous events, config strings, borrowed services and task FIFO.
- ABI 1.1: tracked task IDs/status/result, pending cancellation, typed-event schema validation and config erase.
- ABI 1.2: typed bool/int64/float64 config values, versioned service registration and outstanding-loan protection, cooperative task-cancellation requests, quiescent unsubscribe and logger clear.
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

Validation is only established for actual executed tests. Physical device, performance and binary compatibility require separate proof. See ADRs and PLOG; consult `docs/rules/AGENT_RULES.md`, `docs/rules/PROJECT_RULES.md` and component rules.
