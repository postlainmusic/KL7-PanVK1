# Platform tests
- `platform_test.c`: true C ABI consumer, Android adapter contract, feature unknown/restricted/available, live permission revocation, synchronous event dispatch, resource feedback, module lifecycle and checked shutdown.
- `platform_fault_test.cpp`: invalid adapter, callback reentrancy, exception containment, conflicting generation and malformed schema; assertions run in Release.
- `platform_soak_test.cpp`: 50,000 deterministic event-driven reconcile operations, bounded policy and zero Controller/Foundation worker activity without submitted tasks; not a 24-hour device soak.
- `PLATFORM_TESTS_RULES.md`: test criteria.

- Extended GPU/energy observations are included in immutable event identity, not silently deduplicated by Controller's legacy four-pressure projection.

- `platform_intelligence_test.c`: C ABI regression for Android observation validation, restricted/available/unknown capability mapping, CPU/RAM/thermal/energy policy proxies and fail-closed incomplete samples.

- Android Intelligence 1.1 C regression: memory threshold and lowMemory semantics, normalized multi-core process-CPU proxy, missing thresholds and malformed observation rejection, thermal safety veto. Real-world CPU contention is intentionally not inferred.

- `platform_active_test.c`: C consumer regression for process CPU/IO/RSS delta ownership, invalid monotonic windows, missing fields and safe projection.

- Active v1.1 regression: Android severe thermal, low-memory, power-saver, stale/missing observations, essential-work protection and optional-work deferral.

- Active v1.2 test cases: thread CPU delta valid/missing/backwards/overflow-saturation and no-clobber error handling, without claiming OS-wide CPU utilization.

- v1.3 tests cover owned allocation underflow, invalid size, peak/live counters, observed I/O throughput and invalid Vulkan probe mode.

- `platform_ultimate_test.cpp`: authentic C-linkage implementation acceptance for stale observations, lifecycle foreground/background/shutdown, thermal hysteresis, memory accounting, workload units, callback failure/reentrancy and epoch budgets.

- `platform_ultimate_soak_test.cpp`: 100,000 deterministic session observations and workload-admission iterations across thermal, memory, power, epoch and cooldown transitions, with callback and ledger invariants. Finite synthetic host soak, **not** long Android-device endurance.
- `platform_ultimate_c_test.c`: authentic C99 consumer of Ultimate's separately versioned C ABI.

- Ultimate memory regressions exercise 256/512-byte actual owned allocations, unknown-pointer/double-free rejection, non-reentrant lifecycle and destruction refusal with live heap blocks. 100k-event soak uses 1024-byte actual tracked allocations, not simulated byte reports.

- Active v1.4 C regression verifies malformed cache probe call and truthful NOT_FOUND outside Android. Real Android file I/O requires device execution.

- `platform_ultimate_buffered_test.cpp`: real 1-byte allocation boundary, managed 256-byte scratch, reentrant allocation denial, exception/failure cleanup, quota/metrics/deferred state.
- `platform_android_energy_test.c`: C99 public Android SDK current/voltage input provenance, sign, overflow, unsupported-data and no-clobber validation; does not measure real KL7 watts.

- `platform_compute_spirv_test.cpp`: host checks embedded SPIR-V magic/version/word stream, compute entry point, shader capability and local size. Formal spirv-val validation run is recorded under `active/shaders/`; only Android-device execution can verify the Mali compute pipeline and checksum.
- Active C regression now checks invalid compute mode and conservative non-Android NOT_FOUND without modifying output.

- `platform_render_spirv_test.cpp`: host validates embedded Vulkan 1.0 vertex/fragment shader instruction stream structure and entry-point models, after independent spirv-val run.
- Active C regression checks unsupported GPU render mode and no-clobber behavior on non-Android hosts.

- `platform_host_adapter_test.c`: real host OS CPU/RAM and C ABI adapter validation on Linux/Windows/macOS; absent capability observation must remain UNKNOWN.
- `platform_sdk_integration_test.cpp`: actual C++20 HostView+UltimateView end-to-end host creation, scoped CPU callback, metrics and teardown.

- `platform_ultimate_fault_soak_test.cpp`: deterministic 200,000 real buffered callback attempts under thermal/memory/power/deadline changes, variable 1..256-byte heap allocations, intentional callback errors, exact work-quota accounting and no-leak invariants. This is a finite host-soak, not 72h physical-device endurance.

- `platform_unified_coordinator_test.cpp`: end-to-end 20,000 caller-driven tick regression across CPU/GPU/IO mock work callbacks, real owned scratch allocations, thermal gating, actual battery level and OS available-memory advisories, per-lane budget, stable-ID fairness, deferred operation, error/exception circuit breaker and recovery. The GPU callback in this portable test is a **test workload**, not an assertion that a GPU device executed the shader; the KL7 JNI fixture uses Vulkan for that.
- `platform_unified_coordinator_c_test.c`: pure C99 consumer tests coordinator creation, a real scratch-backed CPU callback, snapshot and ownership teardown.

- `platform_process_isolation_test.cpp`: native host executable child launched without shell; verifies exit 0, exit 7, intentional process abort surviving in supervising process, bounded child timeout and next successful launch. Same executable is then run via the Unified Coordinator callback, verifies two faults trigger a cooldown and next owner tick after cooldown restarts cleanly. OS targets without process spawn return NOT_FOUND; no claim of isolated native function pointers.

- `platform_host_resources_test.c`: C99 native public OS RAM/battery provenance validation, no unknown-field fabrication or clobbered output on unsupported mobile hosts.

- Unified regression adds saturated live-breaker retention, release after cooldown, fixed scratch OS RAM floor, fail-closed unknown noncritical energy and charged-energy limit with real owned allocations.
