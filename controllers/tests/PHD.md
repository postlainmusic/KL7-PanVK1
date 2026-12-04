# Controller tests map

- `specialists_test.c`: legacy C specialist contracts and invalid input checks.
- `autonomy_test.c`: new C ABI 1.1, on-demand snapshots, cache/dedup, capability known/unknown, fixed-point feedback, policy, resource budget, retry/backoff and selective lifecycle with real Foundation.
- `graph_stress_test.cpp`: 10,000-deep chain, cycle detection and selected activation unaffected by unrelated invalid modules.
- `controller_qualification.cpp`: 100,000 reproducible input/model invariant cases.
- `controller_benchmark.cpp`: standalone, opt-in nine-batch timing of pure decisions and registry lookup, no automatic speedup claims.
- `controller_test.c` is located in `master/tests/`; all tests are native, not device execution.

- `autonomy_test.c` validates ABI 1.2 negotiation, in-place capability update and conservative Foundation budget application when policy disables workload.

- `controller_soak_test.cpp`: 10,000 real Controller dependency lifecycle cycles (activate/suspend/resume/stop) plus 100,000 externally triggered policy reconciliations, with zero dedicated Controller worker assumptions. Bounded CI smoke, not a 24-hour endurance certification.

- Optional `controller_benchmark.cpp` additionally measures on-demand snapshots, cached/uncached event reconciliation and hash registry lookup. Nine batch medians are not per-operation p99 or production-device claims.

- `autonomy_test.c` additionally verifies Controller API 1.3 negotiation while preserving old API entrypoint compatibility.

- `autonomy_test.c` checks extended advisory GPU/I/O/energy/latency resource pressures, reason bits, latency priority, validation and safety-policy veto.

- `controller_fault_injection_test.cpp`: deterministic callback failures/throws in six lifecycle stages, reentrancy and blocked Foundation worker with timed stop retry.

- `autonomy_test.c` checks ABI 1.4 negotiation without changing existing policy or legacy behavior expectations.

- `controller_fault_injection_test.cpp` now also runs a real two-thread blocked callback: races to snapshot/get_state/stop are rejected, count stays readable, then cleanup completes under TSan.

- `controller_benchmark.cpp`: additionally records 50,000 individual samples each for policy, indexed lookup, on-demand snapshot and fresh reconciliation, reporting sampled p50/p99/max with explicit clock overhead. Opt-in benchmark only.

- `controller_parallel_test.cpp`: tests genuine independent callback overlap on Foundation workers, required dependency ordering, idempotence and rollback preserving a previously active module after a sibling start failure.

- Parallel rollback fault case now forces the first failed-start shutdown to fail; checked destruction must retry it while keeping a successful sibling alive until safe teardown.

- `hot_module_test.c`: live hot registration, active dependency preservation, required-provider removal rejection, optional consumer survival and failed-shutdown retry before safe unregister.

- `autonomy_test.c` checks that duplicate event generations cannot silently reuse cached decisions after pressure, policy or clock changes, while exact replay stays idempotent.
