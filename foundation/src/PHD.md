# Foundation implementation map

- `foundation.cpp`: private C++20 implementation, static ABI table. Per-context FIFO worker, pending queue max 256, tracked task records max 512, schema registry, synchronous event callbacks, in-memory configuration, borrowed service registry, malloc/free and structured logging.
- ABI v1.0 behavior is retained; v1.1 appends extended task, event and config operations.
- Cancellation applies only to pending tasks. Callback lifetimes and destruction are caller-synchronized. No forced thread termination, telemetry, persistence or OS privilege.
