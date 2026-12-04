# Controllers map

- `CMakeLists.txt`: one C++20 `postlain_controller` static library linked only to Foundation through its public ABI; five CTest consumers (three C clients, two C++ tests), plus opt-in benchmark.
- `master/`: versioned C99 Master API, on-demand reconcile, selective lifecycle, bounded shutdown and Foundation budget application.
- `lifecycle/`: iterative dependency planner, selected dependency closure and pure event-driven recovery/backoff policy.
- `capability/`: classic bitmask checks and versioned observed/unknown capability assessments.
- `policy/`: safety/user/adaptive/default precedence, fixed-point feedback and bounded hysteresis/cooldown.
- `resource/`: pure eligibility/priority/budget planner; no OS privileges or scheduling.
- `tests/`: compiled C/C++ specialist, adaptation, graph depth and integration regression tests.
- No product shell, driver, process sandbox, automatic probe, dedicated Controller worker or background telemetry.

- Master ABI 1.2 adds explicit dependency-aware suspend/resume, caller-event recovery, in-place revocation and strict stop/shutdown retry ownership; no new worker or background daemon.

- 16th CTest is a bounded 10,000-cycle lifecycle and 100,000-event Controller soak smoke.

- ABI 1.3 adds externally sourced capability observation with strict effective-bit computation and lazy cached required reverse dependencies. Controller still performs no platform probing or background work.

- ABI 1.4 selective time-bounded shutdown and deterministic fault injection regression. No timer or worker added to production.

- No-lock, no-worker public operation admission rejects concurrent access without requiring a dedicated Controller mutex; callback and handle lifetimes remain owner-managed.

- ABI 1.5 opt-in independent callback activation dispatches through Foundation's existing worker budget; no additional permanent Controller threads.

- ABI 1.6 supports lifecycle-safe hot plug/unplug without stopping unrelated active modules; reindexing is O(number of registered modules) and allocation happens only on explicit unload.
