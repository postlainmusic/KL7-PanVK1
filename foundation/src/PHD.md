# Foundation implementation map

- `foundation.cpp`: C++20 Foundation, default bounded single FIFO worker and optional bounded fixed 1–16-worker pool, priority dispatch for queued tracked tasks, cooperative cancellation, deadline waits, runtime snapshots, synchronous events with callback isolation/quiescence, structured logging, typed config and borrowed service registry.
- Owns no Controller, app shell, GPU, telemetry, persistent storage or network dependency. Destruction is externally serialized; user callbacks are borrowed and cannot destroy the context.

- Workers are lazy: creation starts 0 threads; queued work spawns at most configured capacity; a 750ms idle grace period retires worker threads, which are joined before their slots are reused. `runtime_stats.worker_count` reports live workers, not configured capacity.

- Task submission wakes a single sleeping worker per queued task; shutdown still wakes the whole pool. Benchmarks exclude the one-time worker startup from warmed steady-state task throughput.

- Worker hot path skips clock/deadline setup when pending tasks exist; activation returns directly for a fully populated pool. Timed retirement only applies while the queue is empty.

- ABI 1.4 implements bounded runtime policy, opt-in priority fairness and counters. Worker slots allocate lazily; retired workers publish an atomic post-unlock marker before joining to avoid mutex-held join deadlock.

- ABI1.4 runtime metrics are opt-in: disabled by default, recording toggled via policy, counters reset on enable transition; no background sampling. Queue-full tracked submissions increment rejected count when opted-in.

- C++20 transparent string-view hashing removes temporary heap string allocations from long-key read/lookup/erase paths. Small-handler synchronous event publish uses inline slots (four subscriptions) before heap overflow.

- ABI1.5 exposes derived lifecycle snapshot and explicit quiescent `runtime_trim`: joins retired worker slots, releases empty task queue blocks/maps while retaining tracked results, config and registered services. No background compaction thread.

- ABI1.6 optional bounded scratch arena: one allocation, aligned bump-allocation, explicit reset/reuse and destroy, no global cache and no per-buffer free or background maintenance.

- In the legacy/default strict-priority and fixed 750ms idle policy, scheduling bypasses queue-tail fairness inspection and adaptive pending peak updates entirely. These opt-in computations remain available only when controllers actually configure fairness or an idle range.

- Legacy/default strict-priority dequeues directly from the ordered queue, with no fairness examination or counter mutation. Fairness remains opt-in.

- Work completion skips adaptive cooldown re-evaluation unless opt-in idle_min_ms differs from idle_max_ms; default fixed grace is not recomputed every idle transition.

- Worker completion fast path now settles running-task state and notifies idle under the same lock that commits its result, avoiding the prior second mutex acquisition when no error logger is dispatched. Error-log callbacks still run outside the lock and remain counted as in-flight. `runtime_trim` catches allocation/other exceptions and returns a C ABI error instead of terminating.

- The last retiring worker performs best-effort zero-task metadata reclamation by swapping only empty task-record, event-inflight and service-loan hash maps. This reclaims unused buckets without background activity or touching unreleased user state; worker-slot storage still requires quiescent trim or context destruction.
