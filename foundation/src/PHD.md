# Foundation implementation map

- `foundation.cpp`: C++20 Foundation, default bounded single FIFO worker and optional bounded fixed 1–16-worker pool, priority dispatch for queued tracked tasks, cooperative cancellation, deadline waits, runtime snapshots, synchronous events with callback isolation/quiescence, structured logging, typed config and borrowed service registry.
- Owns no Controller, app shell, GPU, telemetry, persistent storage or network dependency. Destruction is externally serialized; user callbacks are borrowed and cannot destroy the context.
